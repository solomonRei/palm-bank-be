# Palm Transactions — Financial Asset Transfer Eligibility and Simulation System

**Sistem de verificare și simulare a transferurilor de active financiare**
Учебный проект по дисциплине *Tehnici de proiectare a produselor software*. Автор: Smelov Eduard.

Приложение моделирует работу оператора, который рассматривает заявки на перевод денежных средств
и ценных бумаг между счетами: проверяет заявку по набору правил, объясняет решение
(`ELIGIBLE` / `INELIGIBLE` со списком причин) и выполняет **условный** перевод на тестовых данных.
В коде работают **13 шаблонов проектирования**: 11 из каталога GoF (3 порождающих, 3 структурных,
5 поведенческих) и 2 интеграционных (Transactional Outbox, Idempotent Consumer).

> **Границы симуляции.** Система не выполняет реальных платежей и операций с ценными бумагами,
> не подключается к банкам и брокерам, не рассчитывает курсы и налоги. Счета, владельцы
> (`Client-A` …) и бумаги (`EDU-ACME`, `EDU-BOND`) вымышлены, правила учебные и не являются
> банковской, брокерской или юридической оценкой.

Проект развивает исходный каркас `palm-transactions` (многомодульный Maven, Spring Boot, Flyway,
коды ошибок `ErrorCode`, генерация номеров счетов). Изменения относительно исходной версии —
в разделе [Что изменено в исходном каркасе](#что-изменено-в-исходном-каркасе).

---

## Содержание

- [Технологии и требования](#технологии-и-требования)
- [Запуск](#запуск)
- [Учебные данные](#учебные-данные)
- [Основной сценарий и API](#основной-сценарий-и-api)
- [Бизнес-правила](#бизнес-правила)
- [Архитектура](#архитектура)
- [Паттерны проектирования](#паттерны-проектирования)
- [Защита от повторного и параллельного исполнения](#защита-от-повторного-и-параллельного-исполнения)
- [Тестирование](#тестирование)
- [Структура каталогов](#структура-каталогов)
- [Микросервисы: IAM, EsPortfolio, EligibilityService](#микросервисы-iam-esportfolio-eligibilityservice)
- [v3: ACH, очередь заказов, котировки EOD, алерты, ребалансировка](#v3-ach-очередь-заказов-котировки-eod-алерты-ребалансировка)
- [Бизнес-окно и демо-часы](#бизнес-окно-и-демо-часы)
- [Postman](#postman)
- [Отчёт, UML и веб-клиент](#отчёт-uml-и-веб-клиент)

## Технологии и требования

| | |
|---|---|
| Язык / сборка | Java 17, Maven (через wrapper `./mvnw`, отдельная установка не нужна) |
| Фреймворк | Spring Boot 3.3 (Web, Data JPA, Validation, Actuator), Lombok |
| БД | H2 in-memory в режиме PostgreSQL (по умолчанию), PostgreSQL 16 — профиль `postgres` |
| Миграции | Flyway (`jar/src/main/resources/db/migration`) |
| API-документация | springdoc-openapi, Swagger UI |
| Тесты | JUnit 5, AssertJ, Mockito, Spring Boot Test + MockMvc |
| UML | Mermaid ([docs/UML.md](docs/UML.md)) |

Нужно только **JDK 17+** (проверить: `java -version`). Деньги и количества везде хранятся
в `BigDecimal` / `NUMERIC(19,4)`; `float` и `double` не используются.

## Запуск

Сборка и все тесты (чистая машина, нужен только JDK и интернет для загрузки зависимостей):

```bash
./mvnw clean verify
```

Запуск приложения (порт 8080):

```bash
java -jar jar/target/palm-transactions.jar
```

- Swagger UI: <http://localhost:8080/swagger-ui.html> (корень `/` перенаправляет туда же)
- OpenAPI JSON: <http://localhost:8080/v3/api-docs>
- H2-консоль: <http://localhost:8080/h2-console> (JDBC URL `jdbc:h2:mem:transactions`, user `sa`, без пароля)
- Health: <http://localhost:8080/actuator/health>

Демонстрационный сценарий одной командой (на только что запущенном приложении):

```bash
./demo.sh
```

Готовые запросы для IntelliJ HTTP Client / VS Code REST Client: [docs/api-examples.http](docs/api-examples.http).

**Переключение источника данных о счетах (Adapter)** — профиль `demo-external`:

```bash
java -jar jar/target/palm-transactions.jar --spring.profiles.active=demo-external
```

**Docker (приложение + PostgreSQL 16):**

```bash
docker compose up -d --build
```

Поднимаются два контейнера: `palm-postgres` (порт 5432, данные в томе `postgres-data`) и
`palm-transactions` (порт 8080, профиль `postgres`). Образ собирается многоэтапным
[Dockerfile](Dockerfile): Maven-сборка → JRE 17, приложение запускается не от root.
Схему и учебные данные создаёт Flyway при старте.

**Тестовые акции с реальными котировками:**

```bash
./scripts/seed-stocks.sh
```

[scripts/seed-stocks.sh](scripts/seed-stocks.sh) берёт последние цены из Yahoo Finance
(AAPL, MSFT, GOOGL, AMZN, NVDA, TSLA, META, JPM, V, KO; свой список — `TICKERS="AAPL IBM" ./scripts/seed-stocks.sh`),
записывает акции в `asset` (поля `last_price`, `price_as_of`, видны в `GET /api/assets`) и создаёт
четыре тестовых инвестора `MD200001S`–`MD200004S` с портфелями (BROKERAGE с USD, CUSTODY, FROZEN).
Повторный запуск только обновляет цены, позиции не сбрасываются. Нужны `curl`, `jq`, `docker`.
Цена справочная: правила допуска от неё не зависят.

```bash
docker compose down        # остановить
docker compose down -v     # остановить и удалить данные БД
```

**PostgreSQL без контейнера приложения:**

```bash
docker compose up -d postgres
```

```bash
java -jar jar/target/palm-transactions.jar --spring.profiles.active=postgres
```

Параметры подключения: `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`
(по умолчанию `jdbc:postgresql://localhost:5432/transactions`, `postgres`/`postgres`).

## Учебные данные

Загружаются миграцией `V1.0004__insert_demo_data.sql` при каждом старте (в H2 база создаётся заново).

| id | Номер | Владелец | Тип | Статус | Валюта | Позиции |
|---|---|---|---|---|---|---|
| 1 | MD100001A | Client-A | CURRENT (только деньги) | ACTIVE | USD | 700 USD |
| 2 | MD100002B | Client-B | CURRENT | ACTIVE | USD | 150 USD |
| 3 | MD100003C | Client-C | BROKERAGE (деньги и бумаги) | ACTIVE | USD | 5000 USD, 120 EDU-ACME, 10 EDU-BOND, 5 EDU-HALT |
| 4 | MD100004D | Client-D | BROKERAGE | ACTIVE | USD | 5 EDU-ACME |
| 5 | MD100005E | Client-E | CURRENT | ACTIVE | EUR | 900 EUR |
| 6 | MD100006F | Client-F | CURRENT | **CLOSED** | USD | 50 USD |
| 7 | MD100007G | Client-G | CUSTODY (только бумаги) | ACTIVE | USD | — |
| 8 | MD100008H | Client-H | BROKERAGE | **FROZEN** (может получать, не может отправлять) | USD | 1000 USD |

Активы: `USD`, `EUR`, `MDL` (CASH, 2 знака), `EDU-ACME`, `EDU-BOND` (SECURITY, целые единицы),
`EDU-HALT` (SECURITY, **SUSPENDED** — торги приостановлены). Данные для второго набора правил добавляет миграция `V1.0005__business_rules_v2.sql`.
Шаблон №1 «Monthly USD payout (training)»: со счёта 3, 250 USD, две инструкции.

## Основной сценарий и API

1. `GET /api/accounts` — оператор смотрит счета и остатки.
2. `POST /api/transfers` — создаёт заявку (`DRAFT`).
3. `POST /api/transfers/{id}/eligibility` — проверка: `ELIGIBLE` или `INELIGIBLE` + причины, список проверенных правил, время, версия правил.
4. `POST /api/transfers/{id}/execute` — симуляция исполнения допустимой заявки.
5. `GET /api/accounts/{id}`, `GET /api/transfers/{id}` (заявка + история аудита), `GET /api/audit-events`.

Пример из плана: на счёте 1 — 700 USD; заявка на 1000 USD → `INELIGIBLE`,
`INSUFFICIENT_FUNDS: available 700, requested 1000`. Заявка на 500 USD → `ELIGIBLE`;
после исполнения на счёте 1 — 200 USD, на счёте 2 — 650 USD.

| Метод | Путь | Назначение |
|---|---|---|
| GET | `/api/accounts` | список учебных счетов с позициями |
| GET | `/api/accounts/{id}` | счёт и позиции |
| POST | `/api/accounts` | создать тестовый счёт |
| PUT | `/api/accounts/{id}/positions/{assetCode}` | задать тестовый остаток |
| PUT | `/api/accounts/{id}/status` | сменить статус счёта (ACTIVE/FROZEN/CLOSED) |
| GET | `/api/assets` | справочник активов |
| PUT | `/api/assets/{code}/status` | приостановить / возобновить актив (`SUSPENDED` / `ACTIVE`) |
| POST | `/api/transfers` | создать заявку |
| GET | `/api/transfers?status=` | история заявок (новые сверху) |
| GET | `/api/transfers/{id}` | заявка, последний результат проверки, история аудита |
| POST | `/api/transfers/{id}/eligibility` | проверить заявку |
| POST | `/api/transfers/{id}/approve` | одобрение крупной заявки вторым оператором (`{"approvedBy": "op-boris"}`) |
| POST | `/api/transfers/{id}/execute` | выполнить симуляцию (заголовок `Idempotency-Key` необязателен) |
| POST | `/api/transfer-templates` | создать шаблон |
| GET | `/api/transfer-templates`, `/api/transfer-templates/{id}` | шаблоны |
| POST | `/api/transfer-templates/{id}/copy` | создать заявку из копии шаблона |
| GET | `/api/audit-events?transferId=` | журнал аудита |
| GET | `/api/metrics/account-source` | метрики источника данных (Decorator) |
| GET | `/api/metrics/transfer-statistics` | статистика (Observer) |

**Коды ошибок** (единый формат `ErrorResponse`): `400` — неверный формат/валидация
(например, больше 15 целых или 4 дробных цифр), `404` — нет счёта/заявки/шаблона/актива,
`409` — конфликт состояния: заявка не `ELIGIBLE`, нет обязательного одобрения, одобряет сам автор, уже исполнена, повторная проверка
`COMPLETED`-заявки, провал перепроверки при исполнении, конкурентное изменение.

Нарушение бизнес-правил при **проверке** — это не ошибка API: ответ `200` с решением `INELIGIBLE`
и причинами. Поэтому `POST /api/transfers` принимает, например, отрицательную сумму — проверка объяснит,
что с ней не так.

## Бизнес-правила

Версия правил: `EDU-RULES-1.0` (`app.rules-version`).

**Общие (цепочка, в этом порядке):**

| Правило | Код причины | При нарушении |
|---|---|---|
| AccountsExist | `SENDER_ACCOUNT_NOT_FOUND`, `RECEIVER_ACCOUNT_NOT_FOUND` | **STOP** — дальнейшие правила зависят от данных счёта |
| DistinctAccounts | `SAME_ACCOUNT` | продолжить |
| AccountStatus | `SENDER_ACCOUNT_NOT_ACTIVE` (отправитель не ACTIVE), `RECEIVER_ACCOUNT_NOT_ACTIVE` (получатель CLOSED; FROZEN получать может) | продолжить |
| PositiveAmount | `NON_POSITIVE_AMOUNT` | продолжить |
| AssetKnown | `UNKNOWN_ASSET` | **STOP** — без актива нельзя выбрать стратегию |
| AssetActive | `ASSET_SUSPENDED` — по активу приостановлены операции | продолжить |
| ReceiverSupportsAsset | `RECEIVER_DOES_NOT_SUPPORT_ASSET` | продолжить |
| Balance | `INSUFFICIENT_FUNDS` | продолжить |
| DuplicateTransfer | `DUPLICATE_TRANSFER` — такой же перевод (отправитель, получатель, актив, количество) уже исполнен за последние 10 минут | продолжить |

**Деньги (CashStrategy):**
- валюта получателя совпадает с валютой перевода, конвертации нет (`CURRENCY_MISMATCH`);
- не более 2 знаков после запятой (`PRECISION_EXCEEDED`);
- лимит одной операции 1 000 000 (`LIMIT_EXCEEDED`);
- **дневной лимит исходящих** по типу счёта отправителя и валюте (календарный день UTC):
  CURRENT — 5 000, BROKERAGE — 50 000; учитываются уже исполненные сегодня переводы + текущий
  (`DAILY_LIMIT_EXCEEDED`);
- от 3 000 — **требуется одобрение второго оператора** (условие `APPROVAL_REQUIRED`, см. ниже).

**Бумаги (SecurityStrategy):**
- у отправителя есть именно эта бумага (`SECURITY_NOT_HELD`);
- целое количество (`FRACTIONAL_SECURITY_QUANTITY`);
- лимит 100 000 единиц (`LIMIT_EXCEEDED`);
- от 100 единиц — требуется одобрение второго оператора (`APPROVAL_REQUIRED`).

**Принцип «четырёх глаз».** Крупная заявка получает решение `ELIGIBLE` с условием
`APPROVAL_REQUIRED` (это не причина отказа, а требование перед исполнением). `execute` без одобрения →
`409 APPROVAL_REQUIRED`. Одобрить (`POST /api/transfers/{id}/approve`) может только оператор,
отличный от создателя заявки (`createdBy`) — иначе `409 FOUR_EYES_VIOLATION`; повторное одобрение
и одобрение заявки без такого условия → `409 APPROVAL_NOT_APPLICABLE`. Одобрение и исполнение пишутся
в аудит. Идея взята из исходного palm-transactions (статус `WAITING_APPROVAL` для крупных сумм).

**Решение по сбору причин:** собираются все независимые ошибки; цепочка останавливается только
там, где следующие проверки зависят от отсутствующих данных. Формат чисел: до 15 целых и 4 дробных
цифр (`@Digits`, `NUMERIC(19,4)`).

**Состояния заявки** (`TransferStatus`): `DRAFT → ELIGIBLE | INELIGIBLE`,
`INELIGIBLE → ELIGIBLE | INELIGIBLE` (после изменения тестовых данных),
`ELIGIBLE → ELIGIBLE | INELIGIBLE | COMPLETED`, `COMPLETED` — конечное состояние.
Одобрение — атрибут заявки (`approvalRequired`, `approvedBy`, `approvedAt`), а не отдельный статус:
переход `ELIGIBLE → COMPLETED` для заявки с условием разрешён только после одобрения.

## Архитектура

Модули Maven соответствуют слоям из плана:

| Модуль | Роль (слой плана) | Содержимое |
|---|---|---|
| `common` | общие | `ErrorCode` (код + HTTP-статус), `BusinessException`, `AccountUtils` |
| `domain` | domain + интерфейсы application | модель, состояния, правила (цепочка, стратегии), Builder, Prototype, порты `AccountDataPort`/`AssetCatalog`, события Observer, интерфейсы сервисов и фасада |
| `persistence` | infrastructure (БД) | JPA-сущности, репозитории с блокировками |
| `service` | application + infrastructure | фасад, исполнение, адаптеры, декоратор, Factory Method, слушатели, конфигурация паттернов |
| `api` | api | контроллеры, DTO ответов, `GlobalExceptionHandler`, OpenAPI |
| `jar` | config / запуск | `PalmTransactionsApplication`, `application*.yml`, миграции Flyway, интеграционные тесты |

Поток проверки: `TransferController → TransferEligibilityFacade → TransferRepository (блокировка) →
EligibilityEvaluator → цепочка общих правил (данные через AccountDataPort = AccountMetricsDecorator(адаптер)) →
стратегия актива → EligibilityResult.Builder → смена статуса → сохранение → TransferEventPublisher → ответ`.

Поток исполнения: одна транзакция — блокировка заявки, блокировка позиций, перепроверка по БД,
`TransferWorkflowCreator` создаёт процессор и меняет остатки, статус `COMPLETED`, событие и запись аудита.

Диаграммы компонентов, классов всех паттернов, последовательностей, состояний и ER: **[docs/UML.md](docs/UML.md)**.

## Паттерны проектирования

| # | Паттерн | Задача в проекте | Код | Тесты |
|---|---|---|---|---|
| 1 | **Builder** (порождающий) | Результат проверки собирается по частям несколькими правилами; на выходе один неизменяемый объект, `build()` проверяет обязательные поля | [`EligibilityResult`](domain/src/main/java/com/palm/domain/eligibility/EligibilityResult.java) + `EligibilityResult.Builder`; директор — [`EligibilityEvaluator`](service/src/main/java/com/palm/service/eligibility/EligibilityEvaluator.java) | `EligibilityResultBuilderTest` |
| 2 | **Factory Method** (порождающий) | Денежный перевод и поставка бумаг исполняются разными обработчиками с общим контрактом | [`TransferWorkflowCreator`](service/src/main/java/com/palm/service/workflow/TransferWorkflowCreator.java)`.createProcessor()`, [`CashWorkflowCreator`](service/src/main/java/com/palm/service/workflow/CashWorkflowCreator.java) → `CashProcessor`, [`SecurityWorkflowCreator`](service/src/main/java/com/palm/service/workflow/SecurityWorkflowCreator.java) → `SecurityProcessor` | `WorkflowFactoryMethodTest`, интеграционные |
| 3 | **Prototype** (порождающий) | Оператор копирует подготовленный шаблон, меняет получателя — оригинал и прежние заявки не меняются | [`Prototype`](domain/src/main/java/com/palm/domain/model/Prototype.java), [`TransferTemplate.copy()`](domain/src/main/java/com/palm/domain/model/TransferTemplate.java), [`TransferTemplateServiceImpl`](service/src/main/java/com/palm/service/TransferTemplateServiceImpl.java), `POST /api/transfer-templates/{id}/copy` | `TransferTemplatePrototypeTest`, `templateCopyCreatesNewRequestAndKeepsTemplate` |
| 4 | **Facade** (структурный) | Контроллер вызывает один метод; последовательность подсистем скрыта | [`TransferEligibilityFacade`](domain/src/main/java/com/palm/domain/TransferEligibilityFacade.java), [`TransferEligibilityFacadeImpl`](service/src/main/java/com/palm/service/eligibility/TransferEligibilityFacadeImpl.java) | интеграционные (`TransferApiIntegrationTest`) |
| 5 | **Adapter** (структурный) | Источники данных о счетах разного формата приводятся к доменному `AccountSnapshot` | порт [`AccountDataPort`](domain/src/main/java/com/palm/domain/port/AccountDataPort.java); [`DatabaseAccountAdapter`](service/src/main/java/com/palm/service/source/DatabaseAccountAdapter.java), [`DemoExternalAccountAdapter`](service/src/main/java/com/palm/service/source/DemoExternalAccountAdapter.java) над [`ExternalAccountDto`](service/src/main/java/com/palm/service/source/external/ExternalAccountDto.java) | `DemoExternalAccountAdapterTest`, `AccountSourceSwitchIntegrationTest` |
| 6 | **Decorator** (структурный) | Подсчёт вызовов, попаданий/промахов, ошибок и длительности без изменения адаптера и бизнес-логики | [`AccountMetricsDecorator`](service/src/main/java/com/palm/service/source/AccountMetricsDecorator.java), сборка в [`AccountSourceConfig`](service/src/main/java/com/palm/service/config/AccountSourceConfig.java), `GET /api/metrics/account-source` | `AccountMetricsDecoratorTest`, `decoratorAndStatisticsCountEveryCheck` |
| 7 | **Strategy** (поведенческий) | Разные алгоритмы проверки для денег и бумаг при одном внешнем API | [`AssetEligibilityStrategy`](domain/src/main/java/com/palm/domain/eligibility/strategy/AssetEligibilityStrategy.java), [`CashEligibilityStrategy`](domain/src/main/java/com/palm/domain/eligibility/strategy/CashEligibilityStrategy.java), [`SecurityEligibilityStrategy`](domain/src/main/java/com/palm/domain/eligibility/strategy/SecurityEligibilityStrategy.java), [`AssetStrategyResolver`](domain/src/main/java/com/palm/domain/eligibility/strategy/AssetStrategyResolver.java) | `AssetStrategyTest` |
| 8 | **Chain of Responsibility** (поведенческий) | Независимые общие правила с фиксированным порядком; новое правило = новое звено (так добавлены `AssetActive` и `DuplicateTransfer`) | [`ValidationHandler`](domain/src/main/java/com/palm/domain/eligibility/chain/ValidationHandler.java) и 9 обработчиков в [`chain/`](domain/src/main/java/com/palm/domain/eligibility/chain); конфигурация — [`PatternConfig.validationChain()`](service/src/main/java/com/palm/service/config/PatternConfig.java) | `ValidationChainTest` |
| 9 | **Observer** (поведенческий) | Аудит и статистика не встроены в алгоритм проверки/исполнения | [`TransferEventPublisher`](domain/src/main/java/com/palm/domain/event/TransferEventPublisher.java), [`TransferEventListener`](domain/src/main/java/com/palm/domain/event/TransferEventListener.java), [`AuditListener`](service/src/main/java/com/palm/service/listeners/AuditListener.java), [`StatisticsListener`](service/src/main/java/com/palm/service/listeners/StatisticsListener.java) | `TransferEventPublisherTest`, `ObserverFailureIntegrationTest` |
| 10 | **Template Method** (поведенческий) | Каждое правило одинаково записывает себя, выполняется и решает «дальше или стоп»; `final handle()` не даёт подклассу это пропустить | [`RuleHandler`](domain/src/main/java/com/palm/domain/rules/RuleHandler.java)`.handle()` → абстрактный `check()`; 16 звеньев в [`RulesConfig`](services/eligibility-service/src/main/java/com/palm/eligibility/config/RulesConfig.java), 11 звеньев ACH | `ValidationChainTest`, `AchChainTest` |
| 11 | **State** (поведенческий) | 10 статусов заказа, допустимы только некоторые переходы; граф переходов хранится в самом статусе | [`OrderStatus`](domain/src/main/java/com/palm/domain/order/OrderStatus.java) (`canTransitionTo`, `assertCanTransitionTo`), [`TransactionStatus`](domain/src/main/java/com/palm/domain/order/TransactionStatus.java) | `OrderStatusTest` |
| 12 | **Transactional Outbox** (интеграционный) | Изменение в БД и сообщение в RabbitMQ фиксируются атомарно: команда пишется в `outbox_message` в той же транзакции, relay отправляет её после коммита | [`OutboxRelay`](messaging/src/main/java/com/palm/messaging/outbox/OutboxRelay.java), [`outbox-inbox.sql`](messaging/src/main/resources/db/messaging/outbox-inbox.sql) | интеграционные тесты сервисов |
| 13 | **Idempotent Consumer** (интеграционный) | Повторная доставка сообщения не исполняет перевод дважды | [`InboxGuard`](messaging/src/main/java/com/palm/messaging/inbox/InboxGuard.java), таблица `inbox_message` | `LedgerIntegrationTest.redeliveredMessageAndRepeatedOrderAreAppliedOnce` |

Первые девять участвуют в одном сценарии монолита: оператор копирует шаблон (**Prototype**) и создаёт заявку;
контроллер передаёт её фасаду (**Facade**); данные счетов приходят через адаптер (**Adapter**),
обёрнутый счётчиком (**Decorator**); цепочка проверяет общие условия (**Chain of Responsibility**),
стратегия — правила актива (**Strategy**); **Builder** формирует результат; публикуется событие для
аудита и статистики (**Observer**); при исполнении создатель процесса создаёт нужный обработчик
(**Factory Method**). В микросервисах к ним добавляются Template Method (база всех правил),
State (статусы заказа), Outbox и Idempotent Consumer (обмен через RabbitMQ).

Диаграммы классов всех 11 GoF-паттернов и таблица «почему выбран» — в [docs/UML.md](docs/UML.md)
и в отчёте ([docs/report](docs/report)).

**Почему именно так (обоснования):**

- *Factory Method, а не `switch`*: создатели — полиморфные подклассы с общим методом `execute()`,
  который вызывает фабричный метод и работает с продуктом только через `TransferProcessor`.
  Две разновидности обработчиков реально нужны: деньги нормализуются к масштабу валюты, бумаги
  поставляются целыми единицами (FOP-поставка), разные записи в журнале расчёта.
- *Strategy vs Factory Method*: стратегия отвечает за **проверку** (без побочных эффектов),
  процессор фабричного метода — за **исполнение** (меняет позиции внутри транзакции).
- *Adapter*: правила зависят только от порта `AccountDataPort`. Внешний источник имитируется
  заранее подготовленным JSON ([`demo-external-accounts.json`](service/src/main/resources/demo-external-accounts.json))
  с другим форматом (строковые ссылки `EXT-0000001`, коды продуктов, строковые суммы);
  реальный банковский API не вызывается. Исполнение всегда перепроверяет данные по БД.
- *Observer и надёжность аудита*: события доставляются синхронно в транзакции операции.
  `AuditListener` помечен критическим — его сбой откатывает операцию целиком (нет изменения без
  записи аудита); сбой некритического `StatisticsListener` только логируется и считается.
  Сама статистика обновляется только после коммита транзакции (`afterCommit`), поэтому
  откаченная операция не попадает в счётчики.
- *Prototype*: сохранённый шаблон-оригинал защищён от изменения — модификаторы `with*`/`addInstruction`
  работают только на копии (`id == null`), иначе `IllegalStateException`.
- *Порты истории*: правила, которым нужна история (дневной лимит, дубликаты), зависят от доменного
  порта `TransferHistoryPort`; его реализует адаптер `TransferHistoryAdapter` над репозиторием.

## Защита от повторного и параллельного исполнения

- Заявка блокируется `SELECT … FOR UPDATE` (`TransferRepository.findForUpdate`) — параллельные
  `execute` одной заявки выполняются по очереди; второй видит `COMPLETED` и получает `409`.
- Позиции отправителя и получателя блокируются в фиксированном порядке (по id счёта) — без дедлоков;
  перед списанием правила перепроверяются по актуальным данным БД.
- `@Version` на позициях, счетах и заявках (оптимистическая блокировка) — потерянное обновление
  невозможно; конфликт → `409 CONCURRENT_MODIFICATION`.
- `CHECK (quantity >= 0)` в БД и проверка в `PositionEntity.debit` — второй рубеж от ухода в минус.
- `Idempotency-Key`: повтор исполненной заявки с тем же ключом возвращает сохранённый результат
  (`200`, `replayed=true`), без ключа или с другим ключом — `409 TRANSFER_ALREADY_EXECUTED`.
- Списание, зачисление, статус и запись аудита — в одной транзакции: при любой ошибке не меняется ничего.

## Тестирование

```bash
./mvnw clean verify
```

91 тест: модульные (domain, service) и интеграционные (`jar`, Spring Boot + MockMvc + H2;
каждый Spring-контекст получает свою БД).

| Требование плана | Тест |
|---|---|
| Успешная заявка на деньги и бумаги | `planScenarioOnTrainingData`, `securityTransferUsesSecurityStrategyAndProcessor` |
| Недостаточный остаток; несуществующий, закрытый, тот же счёт | `ValidationChainTest`, `businessRuleViolationsAreExplained` |
| Ноль/минус, неподдерживаемый актив, неверная валюта, точность | `ValidationChainTest`, `AssetStrategyTest`, `businessRuleViolationsAreExplained` |
| Копирование шаблона без изменения оригинала | `TransferTemplatePrototypeTest`, `templateCopyCreatesNewRequestAndKeepsTemplate` |
| Выбор стратегии и обработчика для обоих видов активов | `AssetStrategyTest`, `WorkflowFactoryMethodTest` |
| Порядок правил, причины, независимость проверок, STOP | `ValidationChainTest` |
| Декоратор сохраняет ответ и увеличивает метрику | `AccountMetricsDecoratorTest`, `decoratorAndStatisticsCountEveryCheck` |
| Событие → аудит и статистика; обработка сбоев | `TransferEventPublisherTest`, `ObserverFailureIntegrationTest` |
| Исполнение меняет оба остатка атомарно, отказ — не меняет | `planScenarioOnTrainingData`, `revalidationAtExecutionProtectsAgainstChangedBalances`, `criticalListenerFailureRollsBackExecutionAndAudit` |
| Повторное и конкурентное исполнение без двойного перевода | `repeatedExecutionNeverMovesTwice`, `ConcurrentExecutionIntegrationTest` |
| Разрешённые переходы состояний | `TransferStatusTest` |
| Переключение источника профилем, одинаковый результат | `AccountSourceSwitchIntegrationTest` |
| Ошибки API 400/404/409 | `technicalErrorsMapTo400And404`, `executionRequiresEligibleStatus` |
| Правила v2: одобрение «четырёх глаз», дневной лимит, дубликаты, FROZEN, приостановленный актив | `BusinessRulesV2Test`, `TransferApprovalTest`, `BusinessRulesIntegrationTest` |
| Статистика не учитывает откаченные операции | `criticalListenerFailureRollsBackExecutionAndAudit` |

## Структура каталогов

```
palm-transactions/
├── pom.xml                      родительский POM (модули, версии)
├── mvnw, mvnw.cmd, .mvn/        Maven wrapper
├── Dockerfile                   многоэтапная сборка образа приложения
├── docker-compose.yml           монолит, четыре сервиса, PostgreSQL 16, RabbitMQ 3.13
├── docker/create-databases.sql  базы iam, portfolio, eligibility, alerts
├── scripts/seed-stocks.sh       акции с реальными котировками и тестовые портфели
├── demo.sh                      демонстрационный сценарий монолита (curl)
├── demo-microservices.sh        сквозной асинхронный сценарий через четыре сервиса
├── docs/
│   ├── UML.md                   все диаграммы (Mermaid)
│   ├── microservices.md         контракты сервисов, типы счетов и документов, правила
│   ├── v3-money-movement.md     ACH, заказы и статусы, очередь, политики, алерты, ребалансировка
│   └── api-examples.http        готовые HTTP-запросы
├── common/      com.palm.common       ErrorCode, исключения, утилиты
├── domain/      com.palm.domain       модель, правила, паттерны предметной области, порты, интерфейсы сервисов
│   └── eligibility/{chain,strategy}, ach/{chain}, order/, policy/, rules/, event/, model/, port/
├── messaging/   com.palm.messaging    топология RabbitMQ, контракты сообщений, outbox, inbox
├── persistence/ com.palm.persistence  JPA-сущности и репозитории
├── service/     com.palm.service      реализации сервисов, фасад, адаптеры, декоратор, workflow, слушатели
│   └── config/, eligibility/, listeners/, mappers/, source/, workflow/
├── api/         com.palm.api          REST-контроллеры, DTO, обработка ошибок, OpenAPI
├── jar/         com.palm.transactions запуск, application*.yml, миграции Flyway, интеграционные тесты
└── services/    iam-service, es-portfolio-service, eligibility-service, alert-service
```

## Что изменено в исходном каркасе

- Модель расширена до счетов с несколькими позициями (деньги и ценные бумаги) вместо одного баланса;
  суммы переведены с `Double`/`DOUBLE PRECISION` на `BigDecimal`/`NUMERIC(19,4)`.
- Асинхронное «завершение через 30 секунд» и статус `WAITING_APPROVAL` заменены явным процессом
  «заявка → проверка → симуляция» с фиксированными переходами состояний.
- Удалены OAuth2/JWT-безопасность, роли и иерархия менеджеров: многопользовательская система не входит
  в MVP, а для запуска требовался внешний сервер авторизации. Приложение запускается без внешних сервисов.
- MapStruct заменён ручными мапперами (меньше магии кодогенерации для учебного разбора).
- Добавлены H2 по умолчанию, учебные данные в миграциях, Swagger-описание ошибок, тесты.

## Микросервисы: IAM, EsPortfolio, EligibilityService

Рядом с монолитом (v1, порт 8080) работают три сервиса, у каждого своя база в общем PostgreSQL.
Полное описание контрактов, справочник типов счетов и документов (LOA, SLOA, IRA, UTMA, Medallion)
и таблица правил — в [docs/microservices.md](docs/microservices.md).

| Сервис | Порт | Отвечает за |
|---|---|---|
| **IAM** ([services/iam-service](services/iam-service)) | 8081 | клиенты и KYC, счета и их регистрационный тип (INDIVIDUAL, JOINT, IRA_*, UTMA, TRUST, CORPORATE), владельцы, ограничения (AML_HOLD, ACATS…), документы LOA/SLOA/IRA-форма, операторы и роли |
| **EsPortfolio** ([services/es-portfolio-service](services/es-portfolio-service)) | 8082 | каталог активов с котировками, позиции, расчёт перевода (единственное место, где меняются балансы), оценка портфеля |
| **EligibilityService** ([services/eligibility-service](services/eligibility-service)) | 8083 | заявки, решение о допуске, одобрение «четырёх глаз» по ролям IAM, исполнение-сага, аудит |

EligibilityService использует тот же модуль `domain`, что и монолит: Chain of Responsibility,
Strategy, Builder и Observer переиспользуются без копирования. Данные приходят через Adapter
(`RemoteAccountAdapter` собирает счёт из IAM и позиций EsPortfolio в один `AccountSnapshot`).
В цепочку добавлено шесть звеньев: ограничения счёта, KYC, Rule 144, UTMA, правила IRA, LOA/SLOA/Medallion.

```bash
docker compose up -d --build
```

```bash
./scripts/seed-stocks.sh
```

```bash
./demo-microservices.sh
```

`demo-microservices.sh` — сквозной сценарий через три сервиса с проверкой ожиданий: SLOA, LOA
(регистрация в IAM, расход после исполнения), подписи совладельцев, одобрение по роли APPROVER,
правила IRA, UTMA, AML_HOLD, KYC, Rule 144.

Тесты v2: IAM — 15, EsPortfolio — 17, EligibilityService — 9 (IAM и EsPortfolio подменены),
новые доменные правила — 14 (`RegistrationRulesTest`). Всего по проекту 146 (в v3 — 232, см. ниже).

## v3: ACH, очередь заказов, котировки EOD, алерты, ребалансировка

Полный контракт — [docs/v3-money-movement.md](docs/v3-money-movement.md), диаграммы — раздел 7
[docs/UML.md](docs/UML.md#7-v3-orders-queue-ach-alerts).

| Сервис | Порт | Что добавлено |
|---|---|---|
| **IAM** | 8081 | профиль клиента (контакты, адрес, налоговое резидентство, настройки уведомлений); банковские реквизиты — ACH relationships с проверкой ABA, маскированием номера, микродепозитами; настройки денежных движений счёта (что счёту можно: ACH-ввод/вывод, журналы, вывод бумаг, сторонние переводы, полная приостановка) |
| **EsPortfolio** | 8082 | котировки: последняя сделка, официальная цена закрытия (EOD), предыдущее закрытие, дневные бары, торговая сессия (pre-market / regular / after-hours, America/New_York); исполнение заказов из очереди; ACH-клиринг с возвратами NACHA (R01…R10); остаток, удержания и `withdrawable`; модельные портфели и ребалансировка по правилу 5/25 |
| **EligibilityService** | 8083 | заказы (`OrderStatus`) вместо синхронного исполнения: проверка → одобрение → `submit` (202 QUEUED); ACH-цепочка из 11 звеньев; политики — параметры правил, переопределяемые без изменения кода; слушатель статусов транзакций |
| **AlertService** | 8084 | алерты: перевод получен/отправлен/отклонён, ACH-возврат, перевод не пришёл вовремя (SLA), крупный вывод, новая банковская связь, смена контактов или настроек, требуется ребалансировка; доставка по каналам из профиля IAM; поток SSE |
| **RabbitMQ** | 5672, UI 15672 (palm/palm) | обмен `palm.commands` (команды), `palm.events` (события), `palm.dlx` (мёртвые письма) |

**Как идёт заказ.** `POST /api/transfers` или `/api/ach-transfers` создаёт `DRAFT` → `POST /orders/{id}/eligibility`
(`ELIGIBLE`/`INELIGIBLE`) → `approve` при необходимости → `POST /orders/{id}/submit` с `Idempotency-Key`:
повторная проверка, резерв LOA, статус `QUEUED` и команда `OrderSubmitted` пишутся **в одной транзакции**
(Transactional Outbox) → relay публикует её в RabbitMQ → EsPortfolio исполняет и шлёт
`TransactionStatusChanged` (`PENDING` → `SENT_TO_CLEARING` → `SETTLED` | `RETURNED` | `REJECTED`) →
EligibilityService переводит заказ в `PROCESSING` → `COMPLETED` / `REJECTED` / `RETURNED`, при отказе
возвращает LOA (компенсация). Все потребители идемпотентны (таблица inbox), отравленные сообщения уходят в DLQ.

**Надстройки над кодом.** Пороги и лимиты правил — это `PolicyKey` со значением по умолчанию в коде.
Администратор (роль IAM `ADMIN`) переопределяет их в БД для уровня `GLOBAL`, `ACCOUNT_TYPE`,
`REGISTRATION_TYPE` или конкретного `ACCOUNT`; побеждает самый конкретный. `GET /api/policies/effective?accountId=5`
показывает значение и откуда оно взято, например `ach.withdrawal.approval-threshold = 2500 [REGISTRATION_TYPE=IRA_ROTH]`.
Монолит работает на значениях из кода — поведение v1 не изменилось.
Второй слой — настройки счёта в IAM (`/accounts/{id}/configuration`): правила `JournalEntitlement` и `AchEntitlement`
читают их как разрешения.

**Цепочки правил.** Общая база `RuleHandler<C extends RuleContext>` (Chain of Responsibility + Template Method)
обслуживает обе цепочки: журнальную (`ValidationHandler`, 16 звеньев в сервисе) и ACH (`AchHandler`, 11 звеньев:
счёт → статус/KYC → настройки → банковская связь (одобрена, на имя владельца) → сумма → период ожидания
новой связи → блок после возврата → дневной лимит → `withdrawable` → IRA (налоговый год, лимит взносов,
форма на выплату) → одобрение → дубль). Правила IRA общие для обеих цепочек (`IraRules`).

**Ребалансировка.** У счёта может быть модельный портфель (цели в %, кэш-буфер). После каждого
исполненного перевода бумаг EsPortfolio пересчитывает отклонение: полоса допуска = меньшее из 5 п.п.
и 25 % от цели (правило 5/25). Выход за полосу → событие `RebalanceEvaluated` → алерт `REBALANCE_REQUIRED`;
предложение сделок: сначала продажи перевешенных бумаг, потом покупки на кэш, целыми штуками.

```bash
docker compose up -d --build
```

```bash
./scripts/seed-stocks.sh
```

```bash
./demo-microservices.sh
```

Сидер берёт реальные котировки и месячные дневные бары из Yahoo Finance (незавершённый бар текущей
сессии пропускается, чтобы `eodClose` был официальным закрытием). Демо проверяет 53 ожидания:
очередь и историю статусов, SLOA/LOA, четыре глаза, отмену, привязку банка микродепозитами,
период ожидания, ACH-депозит с удержанием, вывод, возврат R01 и блокировку вывода, политики,
перевод бумаг с проверкой ребалансировки и алерты.

Тесты v3 (всего 232): домен 89 (в т.ч. `AchChainTest`, `OrderStatusTest`), монолит 24 + 8,
IAM 31, EsPortfolio 50, EligibilityService 13, AlertService 17.

## Бизнес-окно и демо-часы

Брокер исполняет денежные движения только в рабочие дни (без биржевых праздников NYSE 2026–2027)
с 09:30 до 16:00 по Нью-Йорку; закрытие 16:00 — конец дня (EOD). Это моделирует
[`BusinessCalendar`](services/es-portfolio-service/src/main/java/com/palm/portfolio/ledger/BusinessCalendar.java):
заказ, пришедший вне окна, получает транзакцию `PENDING` с причиной `AWAITING_BUSINESS_HOURS`
и исполняется при следующем открытии
([`JournalSettlementScheduler`](services/es-portfolio-service/src/main/java/com/palm/portfolio/ledger/JournalSettlementScheduler.java)).
Настройки — `palm.business-hours.*` (`enabled=false` — круглосуточно, так работают тесты).

Чтобы показать ожидание без настоящих выходных, EsPortfolio использует
[`DemoClock`](services/es-portfolio-service/src/main/java/com/palm/portfolio/service/DemoClock.java) —
часы со сдвигом, которые можно переставить через API:

| Запрос | Что делает |
|---|---|
| `GET /api/portfolio/business-window` | открыто ли окно, следующее открытие, время закрытия, причина |
| `GET /api/portfolio/demo-clock` | текущее время сервиса, реальное время, сдвиг |
| `PUT /api/portfolio/demo-clock` | `{"preset":"WEEKEND"}` или `{"localDateTime":"…","zone":"…"}` |
| `DELETE /api/portfolio/demo-clock` | вернуть реальное время |

Пресеты: `REAL`, `WEEKEND`, `AFTER_CUTOFF`, `BEFORE_CUTOFF`, `HOLIDAY`, `MIDDAY`, `NEXT_OPEN`.
В веб-клиенте то же делает переключатель часов в шапке.

## Postman

Коллекция на 90 запросов, сгруппированных по сервисам и сценариям, и окружение для локального запуска:

- [postman/palm-transactions.postman_collection.json](postman/palm-transactions.postman_collection.json)
- [postman/palm-local.postman_environment.json](postman/palm-local.postman_environment.json)

Импорт: Postman → *Import* → оба файла → окружение `palm-local`. Порядок запуска и пояснения —
в [postman/README.md](postman/README.md); коллекция генерируется скриптом `python3 postman/generate.py`.

## Отчёт, UML и веб-клиент

- Отчёт (RU и EN, с титульным листом и содержанием): [docs/report](docs/report).
- UML: [docs/UML.md](docs/UML.md) — компоненты, классы всех паттернов, последовательности, состояния, ER, микросервисы.
- Веб-клиент — отдельный репозиторий `palm-transactions-web` (React 19, Vite): `npm install && npm run dev`,
  затем <http://localhost:5173> при запущенных сервисах (`docker compose up -d --build`).

Полный прогон тестов: `./mvnw clean verify` — 250 тестов (домен 89, монолит 24 + 8, IAM 36,
EsPortfolio 61, EligibilityService 15, AlertService 17).
