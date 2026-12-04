# Микросервисы: IAM, EsPortfolio, EligibilityService

Монолит (`jar`, порт 8080) остаётся учебной версией v1. Рядом работают три сервиса.
У каждого своя база (database per service); общий только модуль `common`. EligibilityService
дополнительно использует `domain` (цепочка правил, стратегии, Builder, Observer).

| Сервис | Модуль | Пакет | Порт | БД | Владеет данными |
|---|---|---|---|---|---|
| IAM | `services/iam-service` | `com.palm.iam` | 8081 | `iam` | клиенты (parties), счета, владельцы, регистрационные типы, ограничения счёта, авторизации LOA/SLOA/IRA-формы, операторы и роли |
| EsPortfolio | `services/es-portfolio-service` | `com.palm.portfolio` | 8082 | `portfolio` | каталог активов и котировки, позиции, расчёты (settlements), оценка портфеля |
| EligibilityService | `services/eligibility-service` | `com.palm.eligibility` | 8083 | `eligibility` | заявки на перевод, решения о допуске, одобрения, исполнение (оркестрация), аудит |

Идентификатор счёта (`accountId`) выдаёт IAM. EsPortfolio хранит позиции по `accountId` без
внешнего ключа: он не знает владельцев и типов счетов. Учебные данные в обоих сервисах
используют одни и те же id 1–14.

## Общие соглашения

- Spring Boot 3.3.5, Java 17, Flyway, JPA `ddl-auto: validate`, springdoc (`/swagger-ui.html`).
- По умолчанию H2 in-memory (`MODE=PostgreSQL`), профиль `postgres` с
  `DATABASE_URL`/`DATABASE_USERNAME`/`DATABASE_PASSWORD`.
- Деньги и количества: `BigDecimal`, в БД `NUMERIC(19,4)`. Время: `Instant` (ISO-8601 UTC), даты: `LocalDate`.
- JSON: BigDecimal без экспоненты (`spring.jackson.generator.write-bigdecimal-as-plain: true`),
  даты строками (`write-dates-as-timestamps: false`).
- Ошибка любого сервиса — одна форма:

```json
{ "timestamp": "2026-12-03T10:00:00Z", "status": 409, "code": "INSUFFICIENT_FUNDS",
  "message": "человекочитаемый текст", "path": "/api/portfolio/settlements" }
```

  `code` машиночитаемый, клиенты (EligibilityService) смотрят именно на него.
  400 — `INVALID_REQUEST` (Bean Validation), 404 — `*_NOT_FOUND`, 409 — бизнес-конфликт.

---

## IAM — порт 8081, база `/api/iam`

### Модель

- **Party** (клиент): `id`, `alias` (вымышленное имя), `partyType` `PERSON|ENTITY`,
  `dateOfBirth` (`null` для ENTITY), `kycStatus` `VERIFIED|PENDING|REJECTED`.
- **Account**: `id`, `accountNum`, `accountType` `CURRENT|BROKERAGE|CUSTODY` (какие активы
  поддерживает: CURRENT — только CASH, CUSTODY — только SECURITY, BROKERAGE — оба),
  `registrationType` (форма собственности, см. ниже), `status` `ACTIVE|FROZEN|CLOSED`,
  `settlementCurrency`, `openedAt` (`LocalDate`), `owners[]`, `restrictions[]`.
- **registrationType**: `INDIVIDUAL, JOINT, IRA_TRADITIONAL, IRA_ROTH, IRA_SEP, IRA_SIMPLE,
  IRA_ROLLOVER, IRA_INHERITED, CUSTODIAL_UTMA, TRUST, CORPORATE`.
- **Owner** (связь счёт–клиент): `partyId`, `role` `PRIMARY|JOINT|CUSTODIAN|MINOR|TRUSTEE|AUTHORIZED_SIGNER`.
- **Restriction**: `code` `AML_HOLD|LEGAL_HOLD|ACATS_IN_PROGRESS|DECEASED_OWNER`, `reason`, `since`.
- **Authorization** (документ на файле): `id`, `accountId` (счёт-отправитель), `type`
  `LOA|SLOA|IRA_DISTRIBUTION_FORM`, `payeeAccountId` (для LOA/SLOA обязателен, для формы `null`),
  `assetCode` (`null` = любой актив), `maxAmount` (`null` = без лимита; лимит на один перевод),
  `validFrom`, `validUntil` (`null` = бессрочно), `status` `ACTIVE|USED|REVOKED`,
  `signedByAllOwners`, `medallionGuaranteed`, `consumedByTransferRef`, `createdAt`.
  LOA одноразовая (ACTIVE → USED), SLOA и IRA_DISTRIBUTION_FORM действуют постоянно.
- **User**: `username`, `displayName`, `roles` (`HO` — Home Office, `FA` — Financial Advisor, `CLIENT`), `active`, `supervisor` (у FA — его HO), `partyId`/`partyAlias` (у CLIENT).

### Эндпоинты

| Метод | Путь | Ответ |
|---|---|---|
| GET | `/accounts` | `AccountInfo[]` |
| GET | `/accounts/{id}` | `AccountInfo`, 404 `ACCOUNT_NOT_FOUND` |
| POST | `/accounts` | 201 `AccountInfo`; тело `{accountNum?, accountType, registrationType, settlementCurrency, owners:[{partyId, role}]}`; номер генерируется, если не задан |
| PUT | `/accounts/{id}/status` | `{status}` → `AccountInfo` |
| POST | `/accounts/{id}/restrictions` | `{code, reason}` → `AccountInfo` (повтор того же кода — без изменений) |
| DELETE | `/accounts/{id}/restrictions/{code}` | `AccountInfo` |
| GET | `/parties`, `/parties/{id}` | `Party[]`, `Party` (404 `PARTY_NOT_FOUND`) |
| POST | `/parties` | 201 `Party`; `{alias, partyType, dateOfBirth?, kycStatus?}` |
| PUT | `/parties/{id}/kyc` | `{kycStatus}` → `Party` |
| GET | `/accounts/{id}/authorizations?activeAt=<Instant>` | `Authorization[]`; с `activeAt` — только `ADA_APPROVED`, у которых `validFrom <= activeAt` и (`validUntil` пуст или `> activeAt`) |
| POST | `/accounts/{id}/authorizations` | 201 `Authorization` в статусе `ADA_PENDING` (`uploadedBy` = текущий пользователь); `{type, payeeAccountId?, assetCode?, maxAmount?, validFrom?, validUntil?, signedByAllOwners, medallionGuaranteed}`; LOA/SLOA без payee, payee = сам счёт, или несуществующий payee → 400 `INVALID_REQUEST`/404 |
| POST | `/authorizations/{authId}/consume` | `{transferRef}` → `Authorization`. только `ADA_APPROVED`; LOA: ADA_APPROVED→USED c `consumedByTransferRef`; повтор с тем же ref → 200 без изменений; USED другим ref или REVOKED → 409 `AUTHORIZATION_NOT_AVAILABLE`. SLOA/форма → 200 без изменений (если ACTIVE) |
| POST | `/authorizations/{authId}/release` | `{transferRef}` → `Authorization`. LOA USED этим ref → ADA_APPROVED (компенсация); уже ADA_APPROVED → 200; USED другим ref → 409 |
| POST | `/authorizations/{authId}/ada/approve` | `{note?}` → `ADA_APPROVED`; только HO (403 `HO_REQUIRED`), не тот, кто загрузил (409 `ADA_FOUR_EYES`) |
| POST | `/authorizations/{authId}/ada/reject` | `{note}` (обязателен) → `ADA_REJECTED`; только HO |
| DELETE | `/authorizations/{authId}` | `Authorization` со статусом REVOKED |
| GET | `/users/{u}/impersonable` | кого `u` может имперсонировать |
| GET | `/users/{u}/impersonation/{target}` | 200 или 403 `IMPERSONATION_DENIED` |
| GET | `/users/{u}/accounts` | id видимых счетов (HO — все, FA — сопровождаемые, CLIENT — свои) |
| GET | `/users`, `/users/{username}` | `User[]`, `User` (404 `USER_NOT_FOUND`) |

`AccountInfo`:

```json
{ "id": 4, "accountNum": "MD100004D", "accountType": "BROKERAGE", "registrationType": "IRA_TRADITIONAL",
  "status": "ACTIVE", "settlementCurrency": "USD", "openedAt": "2018-04-02",
  "owners": [ { "partyId": 3, "alias": "Client-C", "partyType": "PERSON", "role": "PRIMARY",
                "dateOfBirth": "1962-07-01", "kycStatus": "VERIFIED" } ],
  "restrictions": [ { "code": "AML_HOLD", "reason": "...", "since": "2026-11-01T00:00:00Z" } ] }
```

### Учебные данные IAM (Flyway)

Клиенты: 1 Client-A (1985-03-10), 2 Client-B (1990-11-20), 3 Client-C (1962-07-01),
4 Client-D (2001-02-14), 5 Client-E (1995-05-05, KYC `PENDING`), 6 Minor-F (2014-09-09),
7 Edu-Trust (ENTITY), 8 Edu-Corp (ENTITY). Остальные KYC `VERIFIED`.

| id | номер | тип | регистрация | владельцы (роль) | статус / ограничения | открыт |
|---|---|---|---|---|---|---|
| 1 | MD100001A | CURRENT | INDIVIDUAL | A (PRIMARY) | ACTIVE | 2020-01-10 |
| 2 | MD100002B | CURRENT | INDIVIDUAL | B (PRIMARY) | ACTIVE | 2020-02-11 |
| 3 | MD100003C | BROKERAGE | INDIVIDUAL | A (PRIMARY) | ACTIVE | 2021-03-12 |
| 4 | MD100004D | BROKERAGE | IRA_TRADITIONAL | C (PRIMARY) | ACTIVE | 2018-04-02 |
| 5 | MD100005E | BROKERAGE | IRA_ROTH | D (PRIMARY) | ACTIVE | 2022-05-03 |
| 6 | MD100006F | BROKERAGE | JOINT | A (PRIMARY), B (JOINT) | ACTIVE | 2019-06-04 |
| 7 | MD100007G | BROKERAGE | INDIVIDUAL | D (PRIMARY) | ACTIVE | 2023-07-05 |
| 8 | MD100008H | BROKERAGE | INDIVIDUAL | E (PRIMARY) | ACTIVE (KYC PENDING) | 2026-08-06 |
| 9 | MD100009I | BROKERAGE | CUSTODIAL_UTMA | B (CUSTODIAN), F (MINOR) | ACTIVE | 2024-09-07 |
| 10 | MD100010J | CUSTODY | TRUST | Edu-Trust (PRIMARY), C (TRUSTEE) | ACTIVE | 2017-10-08 |
| 11 | MD100011K | BROKERAGE | INDIVIDUAL | B (PRIMARY) | ACTIVE, `AML_HOLD` | 2021-11-09 |
| 12 | MD100012L | BROKERAGE | IRA_SIMPLE | D (PRIMARY) | ACTIVE | 2025-06-01 |
| 13 | MD100013M | BROKERAGE | IRA_INHERITED | C (PRIMARY) | ACTIVE | 2024-01-15 |
| 14 | MD100014N | BROKERAGE | INDIVIDUAL | C (PRIMARY) | ACTIVE | 2016-12-01 |

Авторизации:

| id | счёт → получатель | тип | актив / лимит | срок | все подписали | medallion |
|---|---|---|---|---|---|---|
| 1 | 1 → 2 | SLOA | USD / 1000 | до 2027-12-31 | да | нет |
| 2 | 3 → 2 | LOA | любой / 50000 | до 2027-12-31 | да | нет |
| 3 | 4 | IRA_DISTRIBUTION_FORM | — | бессрочно | да | нет |
| 4 | 6 → 2 | LOA | любой / 5000 | до 2027-12-31 | **нет** | нет |
| 5 | 5 | IRA_DISTRIBUTION_FORM | — | бессрочно | да | нет |
| 6 | 3 → 14 | LOA | любой / — | до 2027-12-31 | да | **да** |

Пользователи: `ho-helen`, `ho-victor` [HO]; `fa-anna` (под ho-helen, счета 1, 2, 3, 6, 9), `fa-boris` (под ho-victor, остальные счета) [FA]; `client-a`…`client-d` [CLIENT, партии 1–4]; `fa-intern` неактивен.
`intern` [] (неактивен: `active=false`).

---

## EsPortfolio — порт 8082, база `/api/portfolio`

### Модель

- **Asset**: `code`, `type` `CASH|SECURITY`, `name`, `currency`, `quantityScale`,
  `status` `ACTIVE|SUSPENDED|RESTRICTED` (RESTRICTED — бумага с ограничительной пометкой, Rule 144),
  `lastPrice` (для CASH = 1), `priceAsOf`.
- **Position**: `accountId`, `assetCode`, `quantity` (≥ 0), `@Version`.
- **Settlement** (журнал движений): `id`, `transferRef` (уникален), `fromAccountId`, `toAccountId`,
  `assetCode`, `quantity`, `category` (`STANDARD|IRA_CONTRIBUTION|IRA_DISTRIBUTION|IRA_TRANSFER|ROTH_CONVERSION`, строка от клиента),
  `fromBalanceAfter`, `toBalanceAfter`, `settledAt`.

### Эндпоинты

| Метод | Путь | Ответ |
|---|---|---|
| GET | `/assets` | `Asset[]` |
| GET | `/assets/{code}` | `Asset`, 404 `ASSET_NOT_FOUND` |
| PUT | `/assets/{code}` | upsert `{type, name, currency, quantityScale, status?, lastPrice?, priceAsOf?}` → `Asset` (для скрипта котировок) |
| PUT | `/assets/{code}/status` | `{status}` → `Asset` |
| GET | `/accounts/{accountId}/positions` | `[{assetCode, assetType, quantity, lastPrice, marketValue, currency}]`; пустой список, если позиций нет (не 404) |
| PUT | `/accounts/{accountId}/positions/{assetCode}` | `{quantity}` → позиция (админ/сидинг; 404 если актива нет) |
| GET | `/accounts/{accountId}/valuation` | `{accountId, positions:[...], totalsByCurrency:{"USD": 1234.50}, valuedAt}` |
| POST | `/settlements` | см. ниже |
| GET | `/settlements/{transferRef}` | `SettlementReceipt`, 404 `SETTLEMENT_NOT_FOUND` |
| GET | `/settlements?accountId=&since=` | движения, где счёт отправитель или получатель |

`POST /settlements` — единственная операция, меняющая позиции. Тело:

```json
{ "transferRef": "TR-15", "fromAccountId": 3, "toAccountId": 14, "assetCode": "EDU-ACME",
  "quantity": 10, "category": "STANDARD" }
```

- В одной транзакции: блокировка позиций `PESSIMISTIC_WRITE` в порядке возрастания `accountId`,
  списание и зачисление (позиция получателя создаётся при необходимости), запись Settlement.
- Ответ 201 `SettlementReceipt`:
  `{settlementId, transferRef, fromAccountId, toAccountId, assetCode, quantity, category, fromBalanceAfter, toBalanceAfter, settledAt, replayed: false}`.
- Повтор с тем же `transferRef` и теми же параметрами → 200, прежняя квитанция, `replayed: true`.
  С другими параметрами → 409 `SETTLEMENT_CONFLICT`.
- Недостаточно средств → 409 `INSUFFICIENT_FUNDS`; актив не ACTIVE → 409 `ASSET_NOT_TRANSFERABLE`;
  неизвестный актив → 404; `quantity <= 0` или одинаковые счета → 400.
- Параллельные расчёты с одним `transferRef` дают ровно одно движение (уникальный индекс + повтор).

### Учебные данные EsPortfolio (Flyway)

Активы: USD, EUR, MDL (CASH, scale 2, price 1); EDU-ACME (SECURITY, 125.50 USD), EDU-BOND (98.20),
EDU-HALT (SUSPENDED, 12.00), EDU-LOCK (RESTRICTED, 40.00). Позиции:

| счёт | позиции |
|---|---|
| 1 | USD 7000 |
| 2 | USD 300 |
| 3 | USD 20000, EDU-ACME 150 |
| 4 | USD 40000, EDU-ACME 50 |
| 5 | USD 6000, EDU-BOND 20 |
| 6 | USD 12000, EDU-ACME 30 |
| 7 | USD 9000 |
| 8 | USD 1000 |
| 9 | USD 4000 |
| 10 | EDU-BOND 500, EDU-LOCK 100 |
| 11 | USD 2500 |
| 12 | USD 3000 |
| 13 | USD 15000 |
| 14 | USD 100000 |

---

## EligibilityService — порт 8083, база `/api`

Принимает решение о допуске перевода и оркеструет исполнение.

| Метод | Путь | Что делает |
|---|---|---|
| POST | `/transfers` | создать заявку DRAFT `{fromAccountId, toAccountId, assetCode, quantity, createdBy}` |
| GET | `/transfers`, `/transfers/{id}` | список / заявка с историей |
| POST | `/transfers/{id}/eligibility` | проверка: decision, reasons, conditions, warnings, category, authorization |
| POST | `/transfers/{id}/approve` | одобряет активный HO (из `X-User`/`X-Impersonate`, иначе `{approvedBy}`); «четыре глаза»: ни создатель, ни тот, кто создавал от его имени |
| POST | `/orders/{id}/document-overrides` | `{conditionCode, reason}` — HO снимает одно DOCUMENT-требование для этого ордера, ордер перепроверяется |
| DELETE | `/orders/{id}/document-overrides/{overrideId}` | снять override, ордер перепроверяется |
| POST | `/transfers/{id}/execute` | заголовок `Idempotency-Key`; повторная проверка → consume LOA в IAM → settlement в EsPortfolio → COMPLETED; при отказе расчёта release LOA (компенсация) |
| POST | `/eligibility/check` | проверка без сохранения заявки (dry-run) |
| GET | `/audit-events`, `/metrics/transfer-statistics` | аудит и статистика |

Клиенты: `services.iam.url` (по умолчанию `http://localhost:8081`), `services.portfolio.url`
(`http://localhost:8082`). Если зависимый сервис недоступен, ответ 503 `DEPENDENCY_UNAVAILABLE`.

---

## Справочник: типы счетов и документов

Собрано по первоисточникам (SEC, IRS, FINRA); практика брокеров отличается от фирмы к фирме.

**Регистрационные типы счетов (`registrationType`)**

| Тип | Что это | Что проверяет EligibilityService |
|---|---|---|
| INDIVIDUAL | один владелец | перевод на счёт с другим составом владельцев — сторонний (third-party) |
| JOINT | совместный (JTWROS / tenants in common) | сторонний перевод: LOA подписана **всеми** владельцами |
| IRA_TRADITIONAL, IRA_ROLLOVER, IRA_SEP | пенсионный, взносы до налогов | взнос только деньгами и только своими, годовой лимит; выплата — налогооблагаемая |
| IRA_ROTH | пенсионный, взносы после налогов | нельзя перевести в pre-tax IRA; ранняя выплата — штраф 10% |
| IRA_SIMPLE | пенсионный план малого бизнеса | первые 2 года — только в другой SIMPLE IRA; ранняя выплата — 25% |
| IRA_INHERITED | унаследованный IRA | без взносов; переводы только в другой inherited IRA |
| CUSTODIAL_UTMA | счёт несовершеннолетнего под управлением опекуна | деньги — подарок ребёнку: только на счёт, где он владелец |
| TRUST | траст | доверенные лица (TRUSTEE) не владельцы; сторонний перевод — подпись всех подписантов |
| CORPORATE | юрлицо | то же, по списку уполномоченных подписантов |

**Документы (`Authorization.type`)**

| Документ | Когда нужен | Что проверяется |
|---|---|---|
| **LOA** — Letter of Authorization | разовый сторонний перевод | на файле, ACTIVE, payee = получатель, актив и лимит покрывают перевод, подписи всех владельцев (JOINT/TRUST/CORPORATE); после исполнения — USED |
| **SLOA** — Standing LOA | регулярные переводы одному получателю (SEC no-action letter, 21.02.2017, 7 условий: получатель зафиксирован клиентом, отзывается клиентом, кастодиан подтверждает и уведомляет) | на файле, ACTIVE, payee/актив/лимит; не расходуется |
| **IRA_DISTRIBUTION_FORM** | выплата из IRA на обычный счёт | на файле; выбор удержания налога (по умолчанию 10%) |
| **Medallion Signature Guarantee** | сторонний перевод на сумму от 100 000 (порог фирмы) | флаг `medallionGuaranteed` у LOA/SLOA; стоимость = количество × `lastPrice` из EsPortfolio |

**Ограничения счёта (`restrictions`)**: `AML_HOLD`, `LEGAL_HOLD`, `ACATS_IN_PROGRESS`
(счёт в процессе переноса к другому брокеру, FINRA Rule 11870), `DECEASED_OWNER`.

Не реализовано, но встречается: доверенность (POA), удержание по FINRA Rule 2165 (подозрение
на эксплуатацию пожилых клиентов), T+1 и неснятые средства (unsettled funds), Reg T free-riding,
проверка OFAC, обратный звонок клиенту (call-back).

Источники: SEC IAA no-action letter 2017 (sec.gov/divisions/investment/noaction/2017/investment-adviser-association-022117-206-4.htm),
IRS лимиты 2026 (irs.gov/newsroom/401k-limit-increases-to-24500-for-2026-ira-limit-increases-to-7500),
IRS SIMPLE IRA (irs.gov/retirement-plans/simple-ira-withdrawal-and-transfer-rules),
IRS ранние выплаты (irs.gov/retirement-plans/plan-participant-employee/retirement-topics-tax-on-early-distributions),
SEC Rule 144 (sec.gov/reports/rule-144-selling-restricted-control-securities),
FINRA Rule 11870 (finra.org/rules-guidance/rulebooks/finra-rules/11870).

## Правила EligibilityService

Цепочка (Chain of Responsibility) собрана в `RulesConfig`; новые звенья выделены.
Монолит использует ту же доменную библиотеку, но короче цепочку — новые звенья ему не подключены.

| # | Звено | Результат |
|---|---|---|
| 1–3 | AccountsExist, DistinctAccounts, AccountStatus | как в монолите |
| 4 | **AccountRestrictions** | `ACCOUNT_RESTRICTED` |
| 5 | **KycVerified** | `KYC_NOT_VERIFIED` |
| 6–8 | PositiveAmount, AssetKnown, AssetActive | как в монолите |
| 9 | **RestrictedSecurity** | `RESTRICTED_SECURITY` (Rule 144) |
| 10–12 | ReceiverSupportsAsset, Balance, DuplicateTransfer | как в монолите |
| 13 | **CustodialAccount** | `UTMA_BENEFIT_RULE` |
| 14 | **IraRules** | категория перевода; `IRA_INKIND_CONTRIBUTION`, `IRA_CONTRIBUTION_LIMIT_EXCEEDED` (7 500 / 8 600 с 50 лет в 2026, 7 000 / 8 000 в 2025, на человека по всем его IRA), `IRA_THIRD_PARTY_FUNDS`, `IRA_INHERITED_RESTRICTED`, `IRA_DISTRIBUTION_THIRD_PARTY`, `IRA_OWNER_MISMATCH`, `IRA_ROTH_TO_PRE_TAX`, `SIMPLE_IRA_TWO_YEAR_RULE`; условие `IRA_DISTRIBUTION_FORM_REQUIRED`; предупреждения `IRA_DISTRIBUTION_TAXABLE`, `EARLY_DISTRIBUTION_PENALTY`, `SIMPLE_IRA_EARLY_PENALTY`, `ROTH_CONVERSION_TAXABLE` |
| 15 | **ThirdPartyAuthorization** | условия `LOA_REQUIRED`, `ALL_OWNER_SIGNATURES_REQUIRED`, `MEDALLION_GUARANTEE_REQUIRED`; выбранный документ (SLOA предпочтительнее LOA) |
| — | CashStrategy / SecurityStrategy | как в монолите (валюта, точность, лимиты, порог одобрения) |

Три вида результата:

- **reasons** — отказ (`INELIGIBLE`);
- **conditions** — допустимо, но до исполнения нужно: одобрение (`kind=APPROVAL`) или документ в IAM (`kind=DOCUMENT`, `missingDocuments`); исполнение без них даёт 409 `APPROVAL_REQUIRED` / `DOCUMENT_REQUIRED`;
- **warnings** — налоговые последствия, исполнение не блокируют.

**Категория перевода** (`category`): `STANDARD`, `IRA_CONTRIBUTION`, `IRA_DISTRIBUTION`, `IRA_TRANSFER`,
`ROTH_CONVERSION`. Передаётся в EsPortfolio вместе с расчётом и хранится в журнале движений.

**Исполнение (сага)**: блокировка заявки → повторная проверка по свежим данным IAM и EsPortfolio →
`consume` разовой LOA в IAM → `POST /settlements` в EsPortfolio (идемпотентно по `TR-{id}`) →
COMPLETED. Если EsPortfolio отказал (`INSUFFICIENT_FUNDS`, `ASSET_NOT_TRANSFERABLE`), LOA
возвращается (`release`, компенсация), заявка становится INELIGIBLE.

## Запуск

```bash
docker compose up -d --build
```

```bash
./scripts/seed-stocks.sh
```

```bash
./demo-microservices.sh
```

Swagger: IAM http://localhost:8081/swagger-ui.html, EsPortfolio http://localhost:8082/swagger-ui.html,
EligibilityService http://localhost:8083/swagger-ui.html.


## Роли, имперсонация, ADA и трассировка (v4)

**Роли.** `HO` (Home Office) — одобрение «четыре глаза», политики, переключатели счёта, ADA-проверка документов,
document overrides; видит всё. `FA` (Financial Advisor) подчиняется HO (`supervisor`), работает со счетами, где он
`advisor`. `CLIENT` видит и двигает деньги только со счетов своей партии.

**Имперсонация.** HO может действовать как любой FA или CLIENT, FA — только как клиенты своих счетов, CLIENT — никак.
При имперсонации действуют права имперсонируемого. Ордер хранит `createdBy` (эффективный пользователь) и
`impersonatedBy` (реальный), аудит пишет «client-a (impersonated by ho-helen)». HO, создавший ордер от чужого имени,
не может его одобрить.

**ADA (Account Document Approval).** Документ (LOA, SLOA, IRA_DISTRIBUTION_FORM) загружается в `ADA_PENDING`, HO
переводит его в `ADA_APPROVED` или `ADA_REJECTED` (с причиной). `ADA_EXPIRED` — вычисляемый статус одобренного
документа с истёкшим `validUntil`. Для eligibility считаются только `ADA_APPROVED`.

**Document overrides.** Не хватает документа → ордер `INELIGIBLE`, причина `DOCUMENT_REQUIRED` (в `documents[]` —
`MISSING` или `PENDING_ADA`, если документ загружен и ждёт проверки). HO может снять требование для конкретного
ордера с указанием причины — тогда `ELIGIBLE` с предупреждением `DOCUMENT_OVERRIDDEN`.

**Заголовки.** Каждый сервис (модуль `messaging`, пакет `trace`) читает и пробрасывает дальше:

| Заголовок | Смысл |
|---|---|
| `X-Correlation-Id` | один id на всю цепочку браузер → сервис → сервис → RabbitMQ → консьюмер; если нет — генерируется; всегда возвращается в ответе |
| `X-User` | реальный пользователь |
| `X-Impersonate` | имперсонируемый пользователь (проверяется через IAM) |

HTTP-вызовы между сервисами (`RestClient`) получают эти заголовки через interceptor. В событиях RabbitMQ envelope
несёт `traceId` и `actor` (`ho-helen>client-a`), а advice на всех `@RabbitListener` восстанавливает их в MDC.
В логах каждая строка: `INFO [corr=<id> user=<real> as=<impersonated>]`, плюс access-лог `palm.trace` на каждый
`/api/` запрос — `grep <corrId>` по логам всех сервисов показывает весь путь запроса.
