# v3: денежные движения, очередь заказов, алерты, котировки, ребалансировка

Расширение микросервисной версии ([microservices.md](microservices.md)). Модель взята у реальных
брокеров (в первую очередь Alpaca Broker API: ACH relationships, transfers, journals JNLC/JNLS,
account configurations, rebalancing portfolios) и правил NACHA/IRS/SEC.

| Сервис | Порт | БД | Что добавляется |
|---|---|---|---|
| IAM | 8081 | `iam` | профиль клиента, банковские реквизиты (ACH relationships), настройки денежных движений счёта, события |
| EsPortfolio | 8082 | `portfolio` | котировки и EOD-цены, исполнение заказов из очереди, транзакции и их статусы, ACH-клиринг (симулятор), ребалансировка |
| EligibilityService | 8083 | `eligibility` | заказы (orders) всех типов, асинхронная отправка в очередь, ACH-правила, политики (настройки поверх кода) |
| **AlertService** | 8084 | `alerts` | новый: алерты по событиям, SLA «перевод не получен», доставка по каналам |
| RabbitMQ | 5672 / 15672 | — | брокер сообщений (`palm` / `palm`) |

## 1. Общий модуль `messaging` (уже готов)

Зависимость `com.palm:transactions-messaging` подключает автоконфигурацию:

- `Topology` — имена обменников, очередей, ключей маршрутизации;
- `EventEnvelope` — общий конверт `{messageId, type, source, correlationId, occurredAt, payload}`;
- `contract.Contracts` — записи-полезные нагрузки (`OrderSubmitted`, `TransactionStatusChanged`,
  `OrderStatusChanged`, `RebalanceEvaluated`, `BankRelationshipChanged`, `ProfileChanged`,
  `AccountConfigurationChanged`);
- `OutboxWriter.enqueue(exchange, routingKey, type, correlationId, payload)` — **только внутри
  бизнес-транзакции** (Transactional Outbox); `OutboxRelay` публикует раз в 300 мс;
- `InboxGuard.firstTime(messageId, consumer)` — идемпотентный потребитель, вызывать внутри транзакции
  обработчика; `false` → сообщение уже обработано, пропустить.

Каждый сервис, подключивший модуль:

1. добавляет Flyway-миграцию с SQL из `messaging/src/main/resources/db/messaging/outbox-inbox.sql`;
2. в `application.yml`:

```yaml
spring:
  rabbitmq:
    host: ${RABBITMQ_HOST:localhost}
    port: ${RABBITMQ_PORT:5672}
    username: ${RABBITMQ_USERNAME:palm}
    password: ${RABBITMQ_PASSWORD:palm}
    publisher-confirm-type: simple
    listener:
      simple:
        acknowledge-mode: auto
        default-requeue-rejected: false     # после ретраев -> DLQ
        retry:
          enabled: true
          max-attempts: 3
          initial-interval: 500ms
```

3. в тестовом `config/application.yml`: `spring.rabbitmq.listener.simple.auto-startup: false`,
   `palm.messaging.relay.enabled: false`; слушателей в тестах вызывают напрямую, `RabbitTemplate` не нужен.

Потребитель принимает `EventEnvelope` (`@RabbitListener(queues = Topology.X) void on(EventEnvelope e)`),
проверяет `e.type()` и читает `payload` через `objectMapper.treeToValue(e.payload(), Contracts.X.class)`.

### Топология

```
palm.commands (direct) --order.submit--------> portfolio.orders          EsPortfolio исполняет заказы
palm.events   (topic)  --transaction.#-------> eligibility.transactions  EligibilityService ведёт статусы заказов
                       --transaction.settled-> portfolio.rebalance       EsPortfolio проверяет отклонение от модели
                       --#-------------------> alerts.events             AlertService
palm.dlx      (direct) --<queue>.dlq---------> <queue>.dlq               сообщения, не обработанные за 3 попытки
```

Ключи событий: `order.status.<status>` (lower-case, например `order.status.queued`),
`transaction.<status>` (`transaction.settled`, `transaction.returned`…),
`portfolio.rebalance.required` / `portfolio.rebalance.evaluated`,
`iam.bank-relationship.<status>`, `iam.profile.changed`, `iam.account-configuration.changed`,
`market.eod.published`.

## 2. Статусы

**OrderStatus** — жизненный цикл поручения клиента (EligibilityService):

```
DRAFT ──check──> ELIGIBLE ──submit──> QUEUED ──> PROCESSING ──> COMPLETED ──(ACH возврат)──> RETURNED
   │                │  ▲                 │            │
   │                ▼  │                 │            └──> REJECTED (бизнес-отказ при исполнении: нет средств, R01…)
   └──────────> INELIGIBLE               └──> FAILED (техническая ошибка, DLQ)
DRAFT / ELIGIBLE / INELIGIBLE ──cancel──> CANCELED
```

**TransactionStatus** — движение в учёте (EsPortfolio), по одному на заказ:

| Статус | Значение |
|---|---|
| `PENDING` | принято к исполнению; для ACH-вывода деньги уже зарезервированы (списаны) |
| `SENT_TO_CLEARING` | ACH: отправлено в банковский клиринг (NACHA), ждём расчёта |
| `SETTLED` | исполнено: позиции изменены (журналы — сразу, ACH — после клиринга) |
| `RETURNED` | ACH возвращён банком (код R01…R29); для вывода деньги возвращены на счёт |
| `REJECTED` | учёт отказал: `INSUFFICIENT_FUNDS`, `INSUFFICIENT_WITHDRAWABLE`, `ASSET_NOT_TRANSFERABLE`… |
| `FAILED` | техническая ошибка |

Сопоставление (делает EligibilityService при получении `TransactionStatusChanged`):
`PENDING`/`SENT_TO_CLEARING` → `PROCESSING`; `SETTLED` → `COMPLETED`; `REJECTED` → `REJECTED`;
`RETURNED` → `REJECTED` (если заказ ещё не завершён) или `RETURNED` (если уже `COMPLETED`); `FAILED` → `FAILED`.
При `REJECTED`/`RETURNED`/`FAILED` разовая LOA возвращается в IAM (компенсация).

**Типы заказов** (`orderType`): `JOURNAL_CASH` (JNLC), `JOURNAL_SECURITIES` (JNLS),
`ACH_DEPOSIT` (INCOMING), `ACH_WITHDRAWAL` (OUTGOING).

**ACH relationship status** (IAM, как у Alpaca + `CANCELED`): создаётся в `PENDING` (банку отправлены
микродепозиты, ждём подтверждения) → `APPROVED` | `REJECTED`; имя владельца банковского счёта не
совпадает с владельцем брокерского счёта → сразу `REJECTED`; `DELETE` → `CANCELED`. `QUEUED`
зарезервирован для внешней верификации (Plaid) и в учебной версии не используется.

## 3. IAM — новые API (`/api/iam`)

### Профиль клиента

`GET /parties/{id}/profile`, `PATCH /parties/{id}/profile` (частичное обновление, поля ниже;
изменение `email`, `phone` или `address` публикует `ProfileChanged` с `iam.profile.changed`):

```json
{ "partyId": 1, "givenName": "Anna", "familyName": "Client-A", "email": "client-a@example.test",
  "phone": "+1-555-0101",
  "address": { "street": "1 Demo St", "city": "Austin", "state": "TX", "postalCode": "78701", "country": "USA" },
  "taxIdType": "SSN", "taxIdLast4": "0101", "citizenship": "USA", "taxResidency": "USA",
  "employmentStatus": "EMPLOYED", "riskTolerance": "MEDIUM", "investmentObjective": "GROWTH",
  "notificationPreferences": { "channels": ["EMAIL", "PUSH"], "mutedAlertTypes": [] },
  "updatedAt": "2026-12-03T10:00:00Z" }
```

Все данные вымышленные, домен `example.test`, телефоны `+1-555-01xx`. Налоговый номер хранится
только последними 4 цифрами.

### Банковские реквизиты — ACH relationships

| Метод | Путь | Ответ |
|---|---|---|
| GET | `/accounts/{id}/bank-relationships` | `BankRelationship[]` |
| POST | `/accounts/{id}/bank-relationships` | 201; `{accountOwnerName, bankName, routingNumber, accountNumber, bankAccountType: CHECKING\|SAVINGS, nickname}` |
| GET | `/bank-relationships/{rid}` | `BankRelationship` |
| GET | `/bank-relationships/{rid}/sandbox/micro-deposits` | `{amounts:[0.32, 0.45]}` — только для учебного стенда |
| POST | `/bank-relationships/{rid}/verify` | `{amounts:[…]}` (порядок не важен) → APPROVED; неверные суммы → 409 `VERIFICATION_FAILED`, после 3 неудач → REJECTED; не `PENDING` → 409 `INVALID_STATUS` |
| DELETE | `/bank-relationships/{rid}` | → `CANCELED` |

Правила IAM:

- `routingNumber` — 9 цифр с контрольной суммой ABA:
  `3·(d1+d4+d7) + 7·(d2+d5+d8) + (d3+d6+d9) ≡ 0 (mod 10)`, иначе 400 `INVALID_ROUTING_NUMBER`;
- `accountNumber` — 4–17 цифр; в ответах только `accountNumberLast4`;
- `ownerNameMatches` = `accountOwnerName` (без регистра и лишних пробелов) совпадает с
  «givenName familyName» одного из бенефициарных владельцев счёта (first-party);
- не больше одной активной связи (`PENDING`/`APPROVED`) на счёт → иначе 409 `BANK_RELATIONSHIP_EXISTS`
  («The account already has an active relationship», как у Alpaca);
- имя не совпадает → связь сохраняется сразу в `REJECTED` (ответ 201, `ownerNameMatches=false`);
- микродепозиты: две суммы 0.01–0.99, детерминированно из id (например `(id*37)%89+10` и `(id*53)%83+11` центов);
- каждое изменение статуса публикует `BankRelationshipChanged` (`iam.bank-relationship.<status>`).

```json
{ "id": 1, "accountId": 1, "status": "APPROVED", "accountOwnerName": "Anna Client-A",
  "ownerNameMatches": true, "bankName": "Demo Federal Bank", "routingNumber": "011000015",
  "accountNumberLast4": "6789", "bankAccountType": "CHECKING", "nickname": "Main checking",
  "createdAt": "…", "approvedAt": "2026-11-01T00:00:00Z", "verificationAttempts": 0 }
```

### Настройки денежных движений счёта (account configuration)

`GET /accounts/{id}/configuration`, `PATCH /accounts/{id}/configuration`
(тело — изменяемые поля + обязательный `updatedBy`; пользователь IAM с ролью `ADMIN`, иначе 403
`ADMIN_REQUIRED`; публикует `AccountConfigurationChanged`):

```json
{ "accountId": 9,
  "achDepositEnabled": true, "achWithdrawalEnabled": false,
  "journalsInEnabled": true, "journalsOutEnabled": true,
  "securitiesTransferOutEnabled": true, "thirdPartyTransfersEnabled": true,
  "transfersSuspended": false,
  "updatedBy": "supervisor", "updatedAt": "…" }
```

Значения по умолчанию — все `true`, `transfersSuspended=false`. `AccountInfo` получает поле
`configuration` с тем же объектом (без `updatedBy/updatedAt`).

### Учебные данные IAM (новая миграция)

Профили для клиентов 1–8: `givenName` Anna, Boris, Clara, Dmitri, Elena, Felix (несовершеннолетний),
Edu-Trust и Edu-Corp — `ENTITY` (`givenName` = полное имя, `familyName` пусто). `familyName` =
текущий alias (Client-A…).

| id | счёт | владелец в банке | статус | одобрена | примечание |
|---|---|---|---|---|---|
| 1 | 1 | Anna Client-A | APPROVED | 2026-09-01 | обычная |
| 2 | 3 | Anna Client-A | APPROVED | **сейчас − 2 дня** | новая связь: период ожидания на вывод |
| 3 | 4 | Clara Client-C | APPROVED | 2025-01-10 | IRA |
| 4 | 7 | Dmitri Client-D | APPROVED | 2025-03-15 | |
| 5 | 2 | Boris Client-B | PENDING | — | ждёт подтверждения микродепозитами |
| 6 | 14 | Edu Holdings LLC | REJECTED | — | **имя не совпадает** (сторонний банк), `ownerNameMatches=false` |
| 7 | 5 | Dmitri Client-D | APPROVED | 2025-02-02 | Roth IRA |

Маршрутные номера валидны по контрольной сумме ABA. «Сейчас − 2 дня» вычисляется в миграции
(`CURRENT_TIMESTAMP - INTERVAL '2' DAY`), чтобы демо не устаревало.

Настройки: счёт 9 (UTMA) — `achWithdrawalEnabled=false`; счёт 13 (inherited IRA) —
`achDepositEnabled=false`; счёт 11 (AML) — `transfersSuspended=true`.

## 4. EsPortfolio — новые API и обработчики (`/api/portfolio`)

### Котировки и цены на конец дня

Актив дополняется полями: `previousClose`, `eodClose`, `eodDate`, `lastTradeAt`, `exchange`
(например `NASDAQ`), `session` (вычисляется).

| Метод | Путь | Ответ |
|---|---|---|
| GET | `/market/quotes/{code}` | `{code, lastPrice, lastTradeAt, previousClose, change, changePct, eodClose, eodDate, session, currency}` |
| GET | `/market/quotes?codes=AAPL,MSFT` | список |
| GET | `/market/bars/{code}?from=&to=` | `[{date, open, high, low, close, adjClose, volume}]` |
| PUT | `/market/bars/{code}` | массовая загрузка баров (сидинг), upsert по `(code, date)`; последний бар обновляет `eodClose/eodDate`, предпоследний — `previousClose` |
| POST | `/market/eod/close` | EOD-закрытие: для каждой бумаги `eodClose := lastPrice`, `eodDate := сегодня (America/New_York)`, бар дня записывается; публикуется `market.eod.published` |

`session` по часам `America/New_York`: `PRE_MARKET` 04:00–09:30, `REGULAR` 09:30–16:00,
`AFTER_HOURS` 16:00–20:00, иначе `CLOSED`; выходные — `CLOSED`; `status=SUSPENDED` → `HALTED`.

Оценка портфеля: `GET /accounts/{id}/valuation?priceBasis=EOD|LAST` (по умолчанию `EOD` —
переоценка по официальной цене закрытия; если `eodClose` нет — `lastPrice`). В ответе `priceBasis`
и для каждой позиции `price`, `priceDate`.

### Деньги: остаток и доступное к выводу

`GET /accounts/{id}/cash` → `[{currency, cash, withdrawable, pendingIncoming, pendingOutgoing, holds:[{transactionId, amount, releaseAt}]}]`

- ACH-депозит после `SETTLED` зачисляется на `cash`, но остаётся в удержании
  `palm.ach.deposit-hold-seconds` (демо: 120 с; в жизни 4–10 рабочих дней);
- `withdrawable = cash − удержания − pendingOutgoing`, не меньше 0.

### Исполнение заказов из очереди

`@RabbitListener(queues = portfolio.orders)` принимает `OrderSubmitted` (идемпотентно через
`InboxGuard` и уникальный `order_ref` транзакции):

| Тип | Обработка | События |
|---|---|---|
| `JOURNAL_CASH`, `JOURNAL_SECURITIES` | в одной транзакции: блокировки позиций по возрастанию id, списание/зачисление (как `POST /settlements`) | `PENDING` → `SETTLED`, или `REJECTED` (`INSUFFICIENT_FUNDS`, `ASSET_NOT_TRANSFERABLE`) |
| `ACH_DEPOSIT` | транзакция `PENDING` → `SENT_TO_CLEARING`, `expectedSettlementAt = now + palm.ach.clearing-seconds` (демо 15 с) | далее клиринг |
| `ACH_WITHDRAWAL` | проверка `withdrawable`; деньги списываются сразу (резерв), `PENDING` → `SENT_TO_CLEARING` | `REJECTED` `INSUFFICIENT_WITHDRAWABLE`, далее клиринг |

ACH-клиринг — `@Scheduled` раз в секунду: транзакции `SENT_TO_CLEARING` с наступившим
`expectedSettlementAt` → `SETTLED` (депозит зачисляется и ставится удержание; вывод завершён) или
`RETURNED`. Возвраты симулируются «магическими» центами суммы, как в банковских песочницах:

| Центы | Код NACHA | Значение |
|---|---|---|
| .01 | R01 | Insufficient Funds |
| .02 | R02 | Account Closed |
| .03 | R03 | No Account / Unable to Locate |
| .04 | R04 | Invalid Account Number |
| .10 | R10 | Customer Advises Not Authorized |

Для возвращённого вывода деньги зачисляются обратно. Каждое изменение статуса публикует
`TransactionStatusChanged` (`transaction.<status>`) через outbox.

`GET /transactions?accountId=&status=`, `GET /transactions/{id}`, `GET /transactions/by-order/{orderRef}`.

Старый синхронный `POST /settlements` остаётся (монолитный путь и обратная совместимость).

### Ребалансировка (модельные портфели)

| Метод | Путь | Ответ |
|---|---|---|
| GET / POST | `/models` | модельные портфели |
| GET / PUT | `/models/{id}` | `{id, name, cashTargetPct, absoluteBandPp, relativeBandPct, minTradeNotional, allocations:[{assetCode, targetPct}]}`; сумма целей + кэш = 100 |
| PUT | `/accounts/{id}/model` | `{modelId}` — назначить модель счёту |
| GET | `/accounts/{id}/drift` | текущее отклонение: по каждой бумаге `targetPct, actualPct, driftPp, outsideBand` |
| POST | `/accounts/{id}/rebalance/proposal` | список сделок (`SELL` перевешенных, затем `BUY` недовешенных на доступный кэш, целые штуки, не меньше `minTradeNotional`) |
| POST | `/accounts/{id}/rebalance/execute` | симуляция исполнения предложения по `lastPrice` (позиции и кэш меняются, сделки записываются) |
| GET | `/accounts/{id}/rebalance/evaluations` | история проверок |

Правило 5/25 (Larry Swedroe): полоса допуска = меньшее из `absoluteBandPp` (5 п.п.) и
`relativeBandPct` % от цели (25%). Цель 40% → коридор 35–45%, цель 10% → 7.5–12.5%.
Выход хотя бы одной бумаги за полосу → `rebalanceRequired`. Предложение: сначала `SELL` (в т.ч. бумаг вне
модели — их цель 0), затем `BUY` на кэш с учётом буфера `cashTargetPct`; заявки меньше
`minTradeNotional` (по умолчанию 1) пропускаются с причиной.
Доли считаются от стоимости счёта по `lastPrice`; бумаги вне модели считаются перевесом (цель 0).

Триггер: слушатель `portfolio.rebalance` на `transaction.settled` для `JOURNAL_SECURITIES` —
проверяются оба счёта, у которых есть модель; результат сохраняется и публикуется
`RebalanceEvaluated` (`portfolio.rebalance.required` или `.evaluated`).

Учебные модели: 1 «Balanced 60/40» (EDU-ACME 30, AAPL 15, MSFT 15, EDU-BOND 35, кэш 5);
2 «Growth» (AAPL 25, MSFT 25, NVDA 20, EDU-ACME 25, кэш 5). Счёт 3 → модель 2, счёт 14 → модель 1.
AAPL/MSFT/NVDA создаются сидингом котировок; если актива ещё нет, миграция создаёт его с
`lastPrice` по умолчанию (AAPL 340, MSFT 470, NVDA 150), сидер позже обновит цены.

## 5. EligibilityService — заказы, ACH-правила, политики

### API (`/api`)

| Метод | Путь | Что делает |
|---|---|---|
| POST | `/transfers` | журнал между счетами (тип по активу: `JOURNAL_CASH`/`JOURNAL_SECURITIES`) |
| POST | `/ach-transfers` | `{accountId, bankRelationshipId, direction: INCOMING\|OUTGOING, amount, createdBy, iraTaxYear?}` |
| GET | `/orders?accountId=&status=&type=` | заказы |
| GET | `/orders/{id}` | заказ с историей статусов |
| POST | `/orders/{id}/eligibility` | проверка (журнал — общая цепочка, ACH — ACH-цепочка) |
| POST | `/orders/{id}/approve` | `{approvedBy}`, роль APPROVER |
| POST | `/orders/{id}/submit` | заголовок `Idempotency-Key`; 202 + заказ в `QUEUED`; повтор с тем же ключом — тот же ответ |
| POST | `/orders/{id}/cancel` | `{canceledBy}`; только до `QUEUED` |
| GET | `/policies` | каталог политик: ключ, тип, значение в коде, описание |
| GET | `/policies/effective?accountId=` | значения для счёта и уровень, откуда взято |
| PUT | `/policies/{key}` | `{scope: GLOBAL\|ACCOUNT_TYPE\|REGISTRATION_TYPE\|ACCOUNT, scopeValue, value, updatedBy}` (роль ADMIN) |
| DELETE | `/policies/{key}?scope=&scopeValue=` | убрать переопределение |

Старые `/transfers/{id}/eligibility|approve|execute` остаются синонимами (`execute` = `submit`).

### Политики — настройки поверх кода

Значение по умолчанию задано в коде (`PolicyKey`), переопределяется в БД. Порядок поиска:
`ACCOUNT` → `REGISTRATION_TYPE` → `ACCOUNT_TYPE` → `GLOBAL` → код.

| Ключ | По умолчанию |
|---|---|
| `cash.approval-threshold` | 3000 |
| `cash.single-transfer-limit` | 1000000 |
| `cash.daily-limit` (по `ACCOUNT_TYPE`: CURRENT 5000, BROKERAGE 50000) | 50000 |
| `security.approval-threshold-units` | 100 |
| `security.max-units` | 100000 |
| `third-party.medallion-threshold` | 100000 |
| `duplicate.window-minutes` | 10 |
| `ach.deposit.daily-limit` | 50000 |
| `ach.withdrawal.daily-limit` | 25000 |
| `ach.single-limit` | 100000 |
| `ach.new-bank.cooling-off-days` | 7 |
| `ach.withdrawal.approval-threshold` | 10000 |
| `ach.return-block-days` | 30 |

### ACH-цепочка (Chain of Responsibility, отдельные звенья)

1. `AchAccountExists` — счёт есть (STOP).
2. `AchAccountStatus` — CLOSED запрещён всегда; FROZEN — только депозит; ограничения счёта; KYC.
3. `AchEntitlement` — настройки IAM: `transfersSuspended`, `achDepositEnabled`/`achWithdrawalEnabled`
   → `TRANSFERS_SUSPENDED`, `ACH_DIRECTION_DISABLED`.
4. `BankRelationshipValid` — связь есть, принадлежит счёту, `APPROVED` → `BANK_RELATIONSHIP_NOT_APPROVED`;
   `ownerNameMatches=false` → `THIRD_PARTY_BANK_ACCOUNT` (только first-party ACH) (STOP при отсутствии).
5. `AchAmount` — > 0, ≤ 2 знаков, валюта USD, ≤ `ach.single-limit`.
6. `BankCoolingOff` — вывод на связь, одобренную меньше `ach.new-bank.cooling-off-days` назад →
   `BANK_COOLING_OFF`.
6a. `AchReturnBlock` — у счёта был ACH-возврат (заказ `REJECTED`/`RETURNED` с кодом R…) за последние
   `ach.return-block-days` → вывод запрещён `RECENT_ACH_RETURN`.
7. `AchDailyLimit` — сумма исполненных за день в этом направлении + текущая ≤ лимита.
8. `WithdrawableCash` — вывод ≤ `withdrawable` из EsPortfolio → `INSUFFICIENT_WITHDRAWABLE`
   (сообщение показывает cash, удержания и доступное).
9. `AchIraRules` — депозит в IRA = взнос (лимит года, inherited — запрещено; `iraTaxYear` — текущий год
   или прошлый только до 15 апреля, иначе `IRA_TAX_YEAR_INVALID`; по умолчанию текущий); вывод из IRA =
   выплата (форма в IAM → условие `IRA_DISTRIBUTION_FORM_REQUIRED`, налоговые предупреждения);
   UTMA — вывод только с одобрением (условие `APPROVAL_REQUIRED`).
10. `AchApproval` — вывод ≥ `ach.withdrawal.approval-threshold` → условие `APPROVAL_REQUIRED`.
11. `AchDuplicate` — такой же ACH за `duplicate.window-minutes`.

Журналы проверяет прежняя цепочка; дополнительно звено `JournalEntitlement`: `transfersSuspended`,
`journalsOutEnabled` (отправитель), `journalsInEnabled` (получатель),
`securitiesTransferOutEnabled` (бумаги), `thirdPartyTransfersEnabled` (сторонний перевод).

### Слушатель транзакций

`@RabbitListener(queues = eligibility.transactions)`: по `TransactionStatusChanged` меняет статус заказа
(сопоставление в разделе 2), пишет историю, публикует `OrderStatusChanged`, при отказе/возврате
возвращает LOA в IAM. Идемпотентно через `InboxGuard`; события о незнакомом заказе пропускаются.

## 6. AlertService — порт 8084, БД `alerts`, `/api/alerts`

Слушает `alerts.events` (все события). Правила (Strategy — по одному классу на тип события):

| Алерт | Когда | Кому (счёт) | Важность |
|---|---|---|---|
| `TRANSFER_RECEIVED` | транзакция `SETTLED`: входящий журнал или ACH-депозит | получатель | INFO |
| `TRANSFER_SENT` | транзакция `SETTLED`: исходящий журнал или ACH-вывод | отправитель | INFO |
| `TRANSFER_REJECTED` | заказ `REJECTED`/`FAILED` | отправитель | WARNING |
| `ACH_RETURNED` | транзакция `RETURNED` (код R…) | счёт ACH | CRITICAL |
| `TRANSFER_DELAYED` | заказ `QUEUED`/`PROCESSING` дольше SLA, «перевод не получен» | отправитель и получатель | WARNING; закрывается (`RESOLVED`), когда заказ завершён |
| `LARGE_WITHDRAWAL` | ACH-вывод `QUEUED` на сумму ≥ `palm.alerts.large-withdrawal` (10000) | счёт | WARNING |
| `NEW_BANK_LINKED` | `BankRelationshipChanged` → `APPROVED` | счёт | WARNING (безопасность) |
| `CONTACT_DETAILS_CHANGED` | `ProfileChanged` | клиент | WARNING (безопасность) |
| `ACCOUNT_SETTINGS_CHANGED` | `AccountConfigurationChanged` | счёт | INFO |
| `REBALANCE_REQUIRED` | `RebalanceEvaluated.rebalanceRequired` | счёт | INFO |
| `BANK_LINK_REJECTED` | `BankRelationshipChanged` → `REJECTED` (несовпадение имени, неудачная верификация) | счёт | WARNING |

SLA (`palm.alerts.sla.journal-seconds: 30`, `palm.alerts.sla.ach-seconds: 90`): AlertService ведёт
таблицу отслеживаемых заказов по `OrderStatusChanged`; `@Scheduled` раз в 5 с создаёт
`TRANSFER_DELAYED` для просроченных.

Доставка: для каждого алерта AlertService берёт владельцев счёта из IAM (`GET /accounts/{id}`) и их
`notificationPreferences` (`GET /parties/{id}/profile`), создаёт записи доставки по каналам
(`EMAIL` → email, `SMS` → телефон, `PUSH`), адрес маскируется (`c***@example.test`); отправка
симулируется (лог + статус `SENT`). Отключённые типы (`mutedAlertTypes`) → `SKIPPED`;
алерты безопасности (`NEW_BANK_LINKED`, `CONTACT_DETAILS_CHANGED`) отключить нельзя.

| Метод | Путь | Ответ |
|---|---|---|
| GET | `/api/alerts?accountId=&type=&status=&severity=` | алерты, новые первыми |
| GET | `/api/alerts/{id}` | алерт с доставками |
| POST | `/api/alerts/{id}/acknowledge` | `{acknowledgedBy}` → `ACKNOWLEDGED` |
| GET | `/api/alerts/summary` | количество по типам и статусам |
| GET | `/api/alerts/stream` | Server-Sent Events: новые алерты в реальном времени |

Алерт: `{id, type, severity, status: OPEN|ACKNOWLEDGED|RESOLVED, accountId, partyId, orderRef,
title, message, dedupKey, createdAt, acknowledgedBy, acknowledgedAt, resolvedAt, deliveries:[{channel, destination, status, sentAt}]}`.
`dedupKey` (например `TRANSFER_RECEIVED:ORD-15:2`) уникален: повторное событие не создаёт дубль.

## 7. Уточнения реализации (сделано, проверено демо)

Реализация следует контракту выше; ниже — решения, принятые по ходу, и места, где код уточняет текст.

**Домен.** `RuleHandler<C extends RuleContext>` — общая база цепочек; `ValidationHandler` (журналы) и
`AchHandler` (ACH) — её наследники. `PolicyKey` хранит значения по умолчанию, `Policies.DEFAULTS` использует
монолит. Новые пакеты: `domain/ach` (+ `ach/chain`), `domain/order` (`OrderStatus`, `TransactionStatus`,
`OrderType`), `domain/policy`, `domain/rules`. `IraRules` — общие правила взносов и выплат IRA для обеих цепочек.

**EligibilityService.**
- Таблица `transfer_request` переименована в `transfer_order` (миграция V3); у ACH-заказа заполнена одна
  сторона: депозит — `to_account_id`, вывод — `from_account_id`; актив всегда `USD`.
- Лимиты и дубли считаются по заказам в `QUEUED`/`PROCESSING`/`COMPLETED`: заказ в очереди уже
  расходует лимит. Взносы IRA через ACH и через журнал суммируются вместе.
- `POST /orders/{id}/submit` при провале повторной проверки отвечает 409 и `accepted=false`, заказ
  переходит в `INELIGIBLE`. Разовая LOA резервируется в IAM при отправке и возвращается при
  `REJECTED`/`RETURNED`/`FAILED`.
- Добавлен `POST /ach-transfers/check` — пробная проверка ACH без сохранения.
- `DELETE /policies/{key}` требует параметр `deletedBy` (пользователь с ролью ADMIN).
- Демо-переопределения в миграции: `ach.withdrawal.approval-threshold = 2500` для `IRA_ROTH`,
  `ach.deposit.daily-limit = 100000` для счёта 1.
- Устаревшие события транзакций (например `PENDING` после `SETTLED`) логируются и пропускаются.

**IAM.** Новые связи нумеруются с 100 (учебные 1–7). Третья неудачная проверка микродепозитов отвечает
409 `VERIFICATION_FAILED` и переводит связь в `REJECTED`. Кастодиан UTMA не считается бенефициаром,
поэтому банк на его имя для UTMA-счёта отклоняется. `ProfileChanged` публикуется также при смене
`notificationPreferences`.

**EsPortfolio.** `withdrawable = cash − удержания` (вывод списывается сразу, поэтому `pendingOutgoing`
не вычитается второй раз). Перевод денег журналом тоже уважает удержания (`INSUFFICIENT_WITHDRAWABLE`).
Нечитаемый заказ или неизвестный тип уходят в DLQ без транзакции. Событие EOD: `MarketEodPublished`
`{eodDate, closes[{code, eodClose, previousClose, currency}]}`. Ребалансировка считает только позиции в USD;
`proposal` в `RebalanceEvaluated` заполняется, только если ребалансировка требуется.

**AlertService.** SLA-часы заказа запускаются с первого события `QUEUED`/`PROCESSING`; `INELIGIBLE` тоже
считается завершением. Получатель без каналов получает EMAIL; канал без адреса в профиле — доставка `FAILED`.
Алерты профиля, настроек и ребалансировки дедуплицируются по сообщению. Отправка симулируется записью в лог.
