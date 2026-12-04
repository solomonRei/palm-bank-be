# Palm Transactions — Financial Asset Transfer Eligibility and Simulation System

**Sistem de verificare și simulare a transferurilor de active financiare**
University project for the course *Tehnici de proiectare a produselor software*. Author: Smelov Eduard.

The application models the work of an operator who reviews requests to transfer cash
and securities between accounts. It checks a request against a set of rules, explains the decision
(`ELIGIBLE` / `INELIGIBLE` with a list of reasons) and performs a **simulated** transfer on test data.
The code uses **13 design patterns**: 11 from the GoF catalog (3 creational, 3 structural,
5 behavioral) and 2 integration patterns (Transactional Outbox, Idempotent Consumer).

> **Simulation boundaries.** The system does not make real payments or securities operations.
> It does not connect to banks or brokers and does not calculate exchange rates or taxes. Accounts, owners
> (`Client-A` …) and securities (`EDU-ACME`, `EDU-BOND`) are fictional. The rules are for training only and are not
> a banking, brokerage or legal assessment.

The project extends the original `palm-transactions` skeleton (multi-module Maven, Spring Boot, Flyway,
`ErrorCode` error codes, account number generation). Changes relative to the original version are listed
in the section [Changes to the original skeleton](#changes-to-the-original-skeleton).

---

## Contents

- [Technologies and requirements](#technologies-and-requirements)
- [Running](#running)
- [Training data](#training-data)
- [Main scenario and API](#main-scenario-and-api)
- [Business rules](#business-rules)
- [Architecture](#architecture)
- [Design patterns](#design-patterns)
- [Protection against repeated and concurrent execution](#protection-against-repeated-and-concurrent-execution)
- [Testing](#testing)
- [Directory structure](#directory-structure)
- [Microservices: IAM, EsPortfolio, EligibilityService](#microservices-iam-esportfolio-eligibilityservice)
- [v3: ACH, order queue, EOD quotes, alerts, rebalancing](#v3-ach-order-queue-eod-quotes-alerts-rebalancing)
- [Business window and demo clock](#business-window-and-demo-clock)
- [Postman](#postman)
- [Report, UML and web client](#report-uml-and-web-client)

## Technologies and requirements

| | |
|---|---|
| Language / build | Java 17, Maven (via the `./mvnw` wrapper, no separate installation needed) |
| Framework | Spring Boot 3.3 (Web, Data JPA, Validation, Actuator), Lombok |
| Database | H2 in-memory in PostgreSQL mode (default), PostgreSQL 16 — `postgres` profile |
| Migrations | Flyway (`jar/src/main/resources/db/migration`) |
| API documentation | springdoc-openapi, Swagger UI |
| Tests | JUnit 5, AssertJ, Mockito, Spring Boot Test + MockMvc |
| UML | Mermaid ([docs/UML.md](docs/UML.md)) |

Only **JDK 17+** is required (check with `java -version`). Money and quantities are always stored
as `BigDecimal` / `NUMERIC(19,4)`; `float` and `double` are not used.

## Running

Build and run all tests (clean machine; only a JDK and internet access for downloading dependencies are needed):

```bash
./mvnw clean verify
```

Start the application (port 8080):

```bash
java -jar jar/target/palm-transactions.jar
```

- Swagger UI: <http://localhost:8080/swagger-ui.html> (the root `/` redirects there too)
- OpenAPI JSON: <http://localhost:8080/v3/api-docs>
- H2 console: <http://localhost:8080/h2-console> (JDBC URL `jdbc:h2:mem:transactions`, user `sa`, no password)
- Health: <http://localhost:8080/actuator/health>

Demo scenario in one command (on a freshly started application):

```bash
./demo.sh
```

Ready-made requests for IntelliJ HTTP Client / VS Code REST Client: [docs/api-examples.http](docs/api-examples.http).

**Switching the account data source (Adapter)** — `demo-external` profile:

```bash
java -jar jar/target/palm-transactions.jar --spring.profiles.active=demo-external
```

**Docker (application + PostgreSQL 16):**

```bash
docker compose up -d --build
```

Two containers start: `palm-postgres` (port 5432, data in the `postgres-data` volume) and
`palm-transactions` (port 8080, `postgres` profile). The image is built by a multi-stage
[Dockerfile](Dockerfile): Maven build → JRE 17; the application does not run as root.
Flyway creates the schema and training data at startup.

**Test stocks with real quotes:**

```bash
./scripts/seed-stocks.sh
```

[scripts/seed-stocks.sh](scripts/seed-stocks.sh) fetches the latest prices from Yahoo Finance
(AAPL, MSFT, GOOGL, AMZN, NVDA, TSLA, META, JPM, V, KO; custom list — `TICKERS="AAPL IBM" ./scripts/seed-stocks.sh`).
It writes the stocks to `asset` (fields `last_price`, `price_as_of`, visible in `GET /api/assets`) and creates
four test investors `MD200001S`–`MD200004S` with portfolios (BROKERAGE with USD, CUSTODY, FROZEN).
A repeated run only updates prices; positions are not reset. Requires `curl`, `jq`, `docker`.
The price is for reference only: eligibility rules do not depend on it.

```bash
docker compose down        # stop
docker compose down -v     # stop and delete database data
```

**PostgreSQL without the application container:**

```bash
docker compose up -d postgres
```

```bash
java -jar jar/target/palm-transactions.jar --spring.profiles.active=postgres
```

Connection settings: `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`
(defaults: `jdbc:postgresql://localhost:5432/transactions`, `postgres`/`postgres`).

## Training data

Loaded by the `V1.0004__insert_demo_data.sql` migration at every startup (H2 recreates the database).

| id | Number | Owner | Type | Status | Currency | Positions |
|---|---|---|---|---|---|---|
| 1 | MD100001A | Client-A | CURRENT (cash only) | ACTIVE | USD | 700 USD |
| 2 | MD100002B | Client-B | CURRENT | ACTIVE | USD | 150 USD |
| 3 | MD100003C | Client-C | BROKERAGE (cash and securities) | ACTIVE | USD | 5000 USD, 120 EDU-ACME, 10 EDU-BOND, 5 EDU-HALT |
| 4 | MD100004D | Client-D | BROKERAGE | ACTIVE | USD | 5 EDU-ACME |
| 5 | MD100005E | Client-E | CURRENT | ACTIVE | EUR | 900 EUR |
| 6 | MD100006F | Client-F | CURRENT | **CLOSED** | USD | 50 USD |
| 7 | MD100007G | Client-G | CUSTODY (securities only) | ACTIVE | USD | — |
| 8 | MD100008H | Client-H | BROKERAGE | **FROZEN** (can receive, cannot send) | USD | 1000 USD |

Assets: `USD`, `EUR`, `MDL` (CASH, 2 decimal places), `EDU-ACME`, `EDU-BOND` (SECURITY, whole units),
`EDU-HALT` (SECURITY, **SUSPENDED** — trading halted). Data for the second rule set is added by the `V1.0005__business_rules_v2.sql` migration.
Template #1 "Monthly USD payout (training)": from account 3, 250 USD, two instructions.

## Main scenario and API

1. `GET /api/accounts` — the operator views accounts and balances.
2. `POST /api/transfers` — creates a request (`DRAFT`).
3. `POST /api/transfers/{id}/eligibility` — check: `ELIGIBLE` or `INELIGIBLE` + reasons, list of checked rules, time, rules version.
4. `POST /api/transfers/{id}/execute` — simulated execution of an eligible request.
5. `GET /api/accounts/{id}`, `GET /api/transfers/{id}` (request + audit history), `GET /api/audit-events`.

Example from the plan: account 1 holds 700 USD; a request for 1000 USD → `INELIGIBLE`,
`INSUFFICIENT_FUNDS: available 700, requested 1000`. A request for 500 USD → `ELIGIBLE`;
after execution account 1 holds 200 USD and account 2 holds 650 USD.

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/accounts` | list of training accounts with positions |
| GET | `/api/accounts/{id}` | account and positions |
| POST | `/api/accounts` | create a test account |
| PUT | `/api/accounts/{id}/positions/{assetCode}` | set a test balance |
| PUT | `/api/accounts/{id}/status` | change account status (ACTIVE/FROZEN/CLOSED) |
| GET | `/api/assets` | asset catalog |
| PUT | `/api/assets/{code}/status` | suspend / resume an asset (`SUSPENDED` / `ACTIVE`) |
| POST | `/api/transfers` | create a request |
| GET | `/api/transfers?status=` | request history (newest first) |
| GET | `/api/transfers/{id}` | request, latest check result, audit history |
| POST | `/api/transfers/{id}/eligibility` | check a request |
| POST | `/api/transfers/{id}/approve` | approval of a large request by a second operator (`{"approvedBy": "op-boris"}`) |
| POST | `/api/transfers/{id}/execute` | run the simulation (`Idempotency-Key` header is optional) |
| POST | `/api/transfer-templates` | create a template |
| GET | `/api/transfer-templates`, `/api/transfer-templates/{id}` | templates |
| POST | `/api/transfer-templates/{id}/copy` | create a request from a copy of a template |
| GET | `/api/audit-events?transferId=` | audit log |
| GET | `/api/metrics/account-source` | data source metrics (Decorator) |
| GET | `/api/metrics/transfer-statistics` | statistics (Observer) |

**Error codes** (single `ErrorResponse` format): `400` — invalid format/validation
(for example, more than 15 integer or 4 fractional digits), `404` — account/request/template/asset not found,
`409` — state conflict: request is not `ELIGIBLE`, required approval is missing, the author approves their own request, already executed, re-check
of a `COMPLETED` request, failed re-check at execution, concurrent modification.

A business rule violation during the **check** is not an API error: the response is `200` with the decision `INELIGIBLE`
and reasons. That is why `POST /api/transfers` accepts, for example, a negative amount — the check will explain
what is wrong with it.

## Business rules

Rules version: `EDU-RULES-1.0` (`app.rules-version`).

**Common (chain, in this order):**

| Rule | Reason code | On violation |
|---|---|---|
| AccountsExist | `SENDER_ACCOUNT_NOT_FOUND`, `RECEIVER_ACCOUNT_NOT_FOUND` | **STOP** — further rules depend on account data |
| DistinctAccounts | `SAME_ACCOUNT` | continue |
| AccountStatus | `SENDER_ACCOUNT_NOT_ACTIVE` (sender is not ACTIVE), `RECEIVER_ACCOUNT_NOT_ACTIVE` (receiver is CLOSED; FROZEN can receive) | continue |
| PositiveAmount | `NON_POSITIVE_AMOUNT` | continue |
| AssetKnown | `UNKNOWN_ASSET` | **STOP** — a strategy cannot be chosen without an asset |
| AssetActive | `ASSET_SUSPENDED` — operations on the asset are suspended | continue |
| ReceiverSupportsAsset | `RECEIVER_DOES_NOT_SUPPORT_ASSET` | continue |
| Balance | `INSUFFICIENT_FUNDS` | continue |
| DuplicateTransfer | `DUPLICATE_TRANSFER` — the same transfer (sender, receiver, asset, quantity) was already executed in the last 10 minutes | continue |

**Cash (CashStrategy):**
- the receiver's currency matches the transfer currency; there is no conversion (`CURRENCY_MISMATCH`);
- no more than 2 decimal places (`PRECISION_EXCEEDED`);
- single operation limit of 1,000,000 (`LIMIT_EXCEEDED`);
- **daily outgoing limit** by sender account type and currency (UTC calendar day):
  CURRENT — 5,000, BROKERAGE — 50,000; transfers already executed today plus the current one are counted
  (`DAILY_LIMIT_EXCEEDED`);
- from 3,000 — **second-operator approval is required** (condition `APPROVAL_REQUIRED`, see below).

**Securities (SecurityStrategy):**
- the sender holds this exact security (`SECURITY_NOT_HELD`);
- whole quantity (`FRACTIONAL_SECURITY_QUANTITY`);
- limit of 100,000 units (`LIMIT_EXCEEDED`);
- from 100 units — second-operator approval is required (`APPROVAL_REQUIRED`).

**Four-eyes principle.** A large request gets the decision `ELIGIBLE` with the condition
`APPROVAL_REQUIRED` (this is not a rejection reason but a requirement before execution). `execute` without approval →
`409 APPROVAL_REQUIRED`. Only an operator other than the request creator (`createdBy`) can approve
(`POST /api/transfers/{id}/approve`); otherwise `409 FOUR_EYES_VIOLATION`. A repeated approval
or an approval of a request without this condition → `409 APPROVAL_NOT_APPLICABLE`. Approval and execution are written
to the audit log. The idea comes from the original palm-transactions (`WAITING_APPROVAL` status for large amounts).

**Reason collection decision:** all independent errors are collected; the chain stops only
where the next checks depend on missing data. Number format: up to 15 integer and 4 fractional
digits (`@Digits`, `NUMERIC(19,4)`).

**Request states** (`TransferStatus`): `DRAFT → ELIGIBLE | INELIGIBLE`,
`INELIGIBLE → ELIGIBLE | INELIGIBLE` (after test data changes),
`ELIGIBLE → ELIGIBLE | INELIGIBLE | COMPLETED`, `COMPLETED` is the final state.
Approval is an attribute of the request (`approvalRequired`, `approvedBy`, `approvedAt`), not a separate status:
the `ELIGIBLE → COMPLETED` transition for a request with the condition is allowed only after approval.

## Architecture

Maven modules match the layers from the plan:

| Module | Role (plan layer) | Contents |
|---|---|---|
| `common` | shared | `ErrorCode` (code + HTTP status), `BusinessException`, `AccountUtils` |
| `domain` | domain + application interfaces | model, states, rules (chain, strategies), Builder, Prototype, `AccountDataPort`/`AssetCatalog` ports, Observer events, service and facade interfaces |
| `persistence` | infrastructure (database) | JPA entities, repositories with locking |
| `service` | application + infrastructure | facade, execution, adapters, decorator, Factory Method, listeners, pattern configuration |
| `api` | api | controllers, response DTOs, `GlobalExceptionHandler`, OpenAPI |
| `jar` | config / startup | `PalmTransactionsApplication`, `application*.yml`, Flyway migrations, integration tests |

Check flow: `TransferController → TransferEligibilityFacade → TransferRepository (lock) →
EligibilityEvaluator → common rules chain (data via AccountDataPort = AccountMetricsDecorator(adapter)) →
asset strategy → EligibilityResult.Builder → status change → save → TransferEventPublisher → response`.

Execution flow: one transaction — lock the request, lock the positions, re-check against the database,
`TransferWorkflowCreator` creates the processor and updates balances, status `COMPLETED`, event and audit record.

Component, class (all patterns), sequence, state and ER diagrams: **[docs/UML.md](docs/UML.md)**.

## Design patterns

| # | Pattern | Purpose in the project | Code | Tests |
|---|---|---|---|---|
| 1 | **Builder** (creational) | The check result is assembled in parts by several rules; the output is one immutable object, `build()` validates required fields | [`EligibilityResult`](domain/src/main/java/com/palm/domain/eligibility/EligibilityResult.java) + `EligibilityResult.Builder`; director — [`EligibilityEvaluator`](service/src/main/java/com/palm/service/eligibility/EligibilityEvaluator.java) | `EligibilityResultBuilderTest` |
| 2 | **Factory Method** (creational) | A cash transfer and a securities delivery are executed by different processors with a common contract | [`TransferWorkflowCreator`](service/src/main/java/com/palm/service/workflow/TransferWorkflowCreator.java)`.createProcessor()`, [`CashWorkflowCreator`](service/src/main/java/com/palm/service/workflow/CashWorkflowCreator.java) → `CashProcessor`, [`SecurityWorkflowCreator`](service/src/main/java/com/palm/service/workflow/SecurityWorkflowCreator.java) → `SecurityProcessor` | `WorkflowFactoryMethodTest`, integration tests |
| 3 | **Prototype** (creational) | The operator copies a prepared template and changes the receiver; the original and earlier requests do not change | [`Prototype`](domain/src/main/java/com/palm/domain/model/Prototype.java), [`TransferTemplate.copy()`](domain/src/main/java/com/palm/domain/model/TransferTemplate.java), [`TransferTemplateServiceImpl`](service/src/main/java/com/palm/service/TransferTemplateServiceImpl.java), `POST /api/transfer-templates/{id}/copy` | `TransferTemplatePrototypeTest`, `templateCopyCreatesNewRequestAndKeepsTemplate` |
| 4 | **Facade** (structural) | The controller calls one method; the sequence of subsystems is hidden | [`TransferEligibilityFacade`](domain/src/main/java/com/palm/domain/TransferEligibilityFacade.java), [`TransferEligibilityFacadeImpl`](service/src/main/java/com/palm/service/eligibility/TransferEligibilityFacadeImpl.java) | integration tests (`TransferApiIntegrationTest`) |
| 5 | **Adapter** (structural) | Account data sources with different formats are converted to the domain `AccountSnapshot` | port [`AccountDataPort`](domain/src/main/java/com/palm/domain/port/AccountDataPort.java); [`DatabaseAccountAdapter`](service/src/main/java/com/palm/service/source/DatabaseAccountAdapter.java), [`DemoExternalAccountAdapter`](service/src/main/java/com/palm/service/source/DemoExternalAccountAdapter.java) over [`ExternalAccountDto`](service/src/main/java/com/palm/service/source/external/ExternalAccountDto.java) | `DemoExternalAccountAdapterTest`, `AccountSourceSwitchIntegrationTest` |
| 6 | **Decorator** (structural) | Counts calls, hits/misses, errors and duration without changing the adapter or business logic | [`AccountMetricsDecorator`](service/src/main/java/com/palm/service/source/AccountMetricsDecorator.java), wired in [`AccountSourceConfig`](service/src/main/java/com/palm/service/config/AccountSourceConfig.java), `GET /api/metrics/account-source` | `AccountMetricsDecoratorTest`, `decoratorAndStatisticsCountEveryCheck` |
| 7 | **Strategy** (behavioral) | Different check algorithms for cash and securities behind one external API | [`AssetEligibilityStrategy`](domain/src/main/java/com/palm/domain/eligibility/strategy/AssetEligibilityStrategy.java), [`CashEligibilityStrategy`](domain/src/main/java/com/palm/domain/eligibility/strategy/CashEligibilityStrategy.java), [`SecurityEligibilityStrategy`](domain/src/main/java/com/palm/domain/eligibility/strategy/SecurityEligibilityStrategy.java), [`AssetStrategyResolver`](domain/src/main/java/com/palm/domain/eligibility/strategy/AssetStrategyResolver.java) | `AssetStrategyTest` |
| 8 | **Chain of Responsibility** (behavioral) | Independent common rules in a fixed order; a new rule = a new link (this is how `AssetActive` and `DuplicateTransfer` were added) | [`ValidationHandler`](domain/src/main/java/com/palm/domain/eligibility/chain/ValidationHandler.java) and 9 handlers in [`chain/`](domain/src/main/java/com/palm/domain/eligibility/chain); configuration — [`PatternConfig.validationChain()`](service/src/main/java/com/palm/service/config/PatternConfig.java) | `ValidationChainTest` |
| 9 | **Observer** (behavioral) | Audit and statistics are not built into the check/execution algorithm | [`TransferEventPublisher`](domain/src/main/java/com/palm/domain/event/TransferEventPublisher.java), [`TransferEventListener`](domain/src/main/java/com/palm/domain/event/TransferEventListener.java), [`AuditListener`](service/src/main/java/com/palm/service/listeners/AuditListener.java), [`StatisticsListener`](service/src/main/java/com/palm/service/listeners/StatisticsListener.java) | `TransferEventPublisherTest`, `ObserverFailureIntegrationTest` |
| 10 | **Template Method** (behavioral) | Every rule records itself, runs and decides "continue or stop" in the same way; `final handle()` prevents a subclass from skipping this | [`RuleHandler`](domain/src/main/java/com/palm/domain/rules/RuleHandler.java)`.handle()` → abstract `check()`; 16 links in [`RulesConfig`](services/eligibility-service/src/main/java/com/palm/eligibility/config/RulesConfig.java), 11 ACH links | `ValidationChainTest`, `AchChainTest` |
| 11 | **State** (behavioral) | 10 order statuses, only some transitions are allowed; the transition graph is stored in the status itself | [`OrderStatus`](domain/src/main/java/com/palm/domain/order/OrderStatus.java) (`canTransitionTo`, `assertCanTransitionTo`), [`TransactionStatus`](domain/src/main/java/com/palm/domain/order/TransactionStatus.java) | `OrderStatusTest` |
| 12 | **Transactional Outbox** (integration) | A database change and a RabbitMQ message are committed atomically: the command is written to `outbox_message` in the same transaction, and the relay sends it after commit | [`OutboxRelay`](messaging/src/main/java/com/palm/messaging/outbox/OutboxRelay.java), [`outbox-inbox.sql`](messaging/src/main/resources/db/messaging/outbox-inbox.sql) | service integration tests |
| 13 | **Idempotent Consumer** (integration) | Redelivery of a message does not execute a transfer twice | [`InboxGuard`](messaging/src/main/java/com/palm/messaging/inbox/InboxGuard.java), `inbox_message` table | `LedgerIntegrationTest.redeliveredMessageAndRepeatedOrderAreAppliedOnce` |

The first nine take part in one monolith scenario: the operator copies a template (**Prototype**) and creates a request;
the controller passes it to the facade (**Facade**); account data comes through the adapter (**Adapter**),
wrapped in a counter (**Decorator**); the chain checks common conditions (**Chain of Responsibility**),
the strategy checks asset rules (**Strategy**); **Builder** forms the result; an event is published for
audit and statistics (**Observer**); at execution the workflow creator creates the right processor
(**Factory Method**). The microservices add Template Method (the base of all rules),
State (order statuses), Outbox and Idempotent Consumer (messaging over RabbitMQ).

Class diagrams of all 11 GoF patterns and the "why chosen" table are in [docs/UML.md](docs/UML.md)
and in the report ([docs/report](docs/report)).

**Why it is done this way (rationale):**

- *Factory Method, not `switch`*: creators are polymorphic subclasses with a common `execute()` method,
  which calls the factory method and works with the product only through `TransferProcessor`.
  Two kinds of processors are really needed: cash is normalized to the currency scale, securities
  are delivered in whole units (FOP delivery), and they write different settlement log records.
- *Strategy vs Factory Method*: the strategy is responsible for the **check** (no side effects),
  the factory method processor for **execution** (changes positions inside a transaction).
- *Adapter*: rules depend only on the `AccountDataPort` port. The external source is simulated
  by a prepared JSON file ([`demo-external-accounts.json`](service/src/main/resources/demo-external-accounts.json))
  with a different format (string references `EXT-0000001`, product codes, string amounts);
  no real banking API is called. Execution always re-checks data against the database.
- *Observer and audit reliability*: events are delivered synchronously within the operation's transaction.
  `AuditListener` is marked critical — its failure rolls back the whole operation (no change without
  an audit record); a failure of the non-critical `StatisticsListener` is only logged and counted.
  The statistics themselves are updated only after the transaction commits (`afterCommit`), so
  a rolled-back operation does not reach the counters.
- *Prototype*: a saved original template is protected from changes — the `with*`/`addInstruction` modifiers
  work only on a copy (`id == null`), otherwise `IllegalStateException`.
- *History ports*: rules that need history (daily limit, duplicates) depend on the domain
  port `TransferHistoryPort`; it is implemented by the `TransferHistoryAdapter` adapter over the repository.

## Protection against repeated and concurrent execution

- The request is locked with `SELECT … FOR UPDATE` (`TransferRepository.findForUpdate`) — concurrent
  `execute` calls for one request run in turn; the second one sees `COMPLETED` and gets `409`.
- Sender and receiver positions are locked in a fixed order (by account id) — no deadlocks;
  before debiting, the rules are re-checked against current database data.
- `@Version` on positions, accounts and requests (optimistic locking) — a lost update
  is impossible; a conflict → `409 CONCURRENT_MODIFICATION`.
- `CHECK (quantity >= 0)` in the database and the check in `PositionEntity.debit` — a second barrier against negative balances.
- `Idempotency-Key`: repeating an executed request with the same key returns the stored result
  (`200`, `replayed=true`); without a key or with a different key — `409 TRANSFER_ALREADY_EXECUTED`.
- Debit, credit, status and audit record are in one transaction: on any error nothing changes.

## Testing

```bash
./mvnw clean verify
```

91 tests: unit (domain, service) and integration (`jar`, Spring Boot + MockMvc + H2;
each Spring context gets its own database).

| Plan requirement | Test |
|---|---|
| Successful cash and securities request | `planScenarioOnTrainingData`, `securityTransferUsesSecurityStrategyAndProcessor` |
| Insufficient balance; nonexistent, closed, same account | `ValidationChainTest`, `businessRuleViolationsAreExplained` |
| Zero/negative, unsupported asset, wrong currency, precision | `ValidationChainTest`, `AssetStrategyTest`, `businessRuleViolationsAreExplained` |
| Copying a template without changing the original | `TransferTemplatePrototypeTest`, `templateCopyCreatesNewRequestAndKeepsTemplate` |
| Strategy and processor selection for both asset kinds | `AssetStrategyTest`, `WorkflowFactoryMethodTest` |
| Rule order, reasons, independent checks, STOP | `ValidationChainTest` |
| Decorator keeps the response and increments the metric | `AccountMetricsDecoratorTest`, `decoratorAndStatisticsCountEveryCheck` |
| Event → audit and statistics; failure handling | `TransferEventPublisherTest`, `ObserverFailureIntegrationTest` |
| Execution changes both balances atomically, a failure changes nothing | `planScenarioOnTrainingData`, `revalidationAtExecutionProtectsAgainstChangedBalances`, `criticalListenerFailureRollsBackExecutionAndAudit` |
| Repeated and concurrent execution without a double transfer | `repeatedExecutionNeverMovesTwice`, `ConcurrentExecutionIntegrationTest` |
| Allowed state transitions | `TransferStatusTest` |
| Switching the source by profile, same result | `AccountSourceSwitchIntegrationTest` |
| API errors 400/404/409 | `technicalErrorsMapTo400And404`, `executionRequiresEligibleStatus` |
| v2 rules: four-eyes approval, daily limit, duplicates, FROZEN, suspended asset | `BusinessRulesV2Test`, `TransferApprovalTest`, `BusinessRulesIntegrationTest` |
| Statistics do not count rolled-back operations | `criticalListenerFailureRollsBackExecutionAndAudit` |

## Directory structure

```
palm-transactions/
├── pom.xml                      parent POM (modules, versions)
├── mvnw, mvnw.cmd, .mvn/        Maven wrapper
├── Dockerfile                   multi-stage build of the application image
├── docker-compose.yml           monolith, four services, PostgreSQL 16, RabbitMQ 3.13
├── docker/create-databases.sql  databases iam, portfolio, eligibility, alerts
├── scripts/seed-stocks.sh       stocks with real quotes and test portfolios
├── demo.sh                      monolith demo scenario (curl)
├── demo-microservices.sh        end-to-end asynchronous scenario across four services
├── docs/
│   ├── UML.md                   all diagrams (Mermaid)
│   ├── microservices.md         service contracts, account and document types, rules
│   ├── v3-money-movement.md     ACH, orders and statuses, queue, policies, alerts, rebalancing
│   └── api-examples.http        ready-made HTTP requests
├── common/      com.palm.common       ErrorCode, exceptions, utilities
├── domain/      com.palm.domain       model, rules, domain patterns, ports, service interfaces
│   └── eligibility/{chain,strategy}, ach/{chain}, order/, policy/, rules/, event/, model/, port/
├── messaging/   com.palm.messaging    RabbitMQ topology, message contracts, outbox, inbox
├── persistence/ com.palm.persistence  JPA entities and repositories
├── service/     com.palm.service      service implementations, facade, adapters, decorator, workflow, listeners
│   └── config/, eligibility/, listeners/, mappers/, source/, workflow/
├── api/         com.palm.api          REST controllers, DTOs, error handling, OpenAPI
├── jar/         com.palm.transactions startup, application*.yml, Flyway migrations, integration tests
└── services/    iam-service, es-portfolio-service, eligibility-service, alert-service
```

## Changes to the original skeleton

- The model is extended to accounts with several positions (cash and securities) instead of a single balance;
  amounts moved from `Double`/`DOUBLE PRECISION` to `BigDecimal`/`NUMERIC(19,4)`.
- The asynchronous "completion after 30 seconds" and the `WAITING_APPROVAL` status are replaced by an explicit process
  "request → check → simulation" with fixed state transitions.
- OAuth2/JWT security, roles and the manager hierarchy were removed: a multi-user system is not part
  of the MVP, and running it required an external authorization server. The application starts without external services.
- MapStruct is replaced by hand-written mappers (less code-generation magic for study purposes).
- Added: H2 by default, training data in migrations, Swagger error descriptions, tests.

## Microservices: IAM, EsPortfolio, EligibilityService

Next to the monolith (v1, port 8080) three services run, each with its own database in a shared PostgreSQL.
Full contract descriptions, the reference of account and document types (LOA, SLOA, IRA, UTMA, Medallion)
and the rules table are in [docs/microservices.md](docs/microservices.md).

| Service | Port | Responsible for |
|---|---|---|
| **IAM** ([services/iam-service](services/iam-service)) | 8081 | clients and KYC, accounts and their registration type (INDIVIDUAL, JOINT, IRA_*, UTMA, TRUST, CORPORATE), owners, restrictions (AML_HOLD, ACATS…), LOA/SLOA/IRA form documents, operators and roles |
| **EsPortfolio** ([services/es-portfolio-service](services/es-portfolio-service)) | 8082 | asset catalog with quotes, positions, transfer settlement (the only place where balances change), portfolio valuation |
| **EligibilityService** ([services/eligibility-service](services/eligibility-service)) | 8083 | requests, eligibility decision, four-eyes approval by IAM roles, execution saga, audit |

EligibilityService uses the same `domain` module as the monolith: Chain of Responsibility,
Strategy, Builder and Observer are reused without copying. Data comes through an Adapter
(`RemoteAccountAdapter` builds an account from IAM and EsPortfolio positions into one `AccountSnapshot`).
Six links are added to the chain: account restrictions, KYC, Rule 144, UTMA, IRA rules, LOA/SLOA/Medallion.

```bash
docker compose up -d --build
```

```bash
./scripts/seed-stocks.sh
```

```bash
./demo-microservices.sh
```

`demo-microservices.sh` is an end-to-end scenario across three services with expectation checks: SLOA, LOA
(registration in IAM, consumption after execution), co-owner signatures, approval by the APPROVER role,
IRA rules, UTMA, AML_HOLD, KYC, Rule 144.

v2 tests: IAM — 15, EsPortfolio — 17, EligibilityService — 9 (IAM and EsPortfolio are mocked),
new domain rules — 14 (`RegistrationRulesTest`). Project total: 146 (232 in v3, see below).

## v3: ACH, order queue, EOD quotes, alerts, rebalancing

Full contract — [docs/v3-money-movement.md](docs/v3-money-movement.md), diagrams — section 7 of
[docs/UML.md](docs/UML.md#7-v3-orders-queue-ach-alerts).

| Service | Port | What was added |
|---|---|---|
| **IAM** | 8081 | client profile (contacts, address, tax residency, notification settings); bank details — ACH relationships with ABA validation, number masking, micro-deposits; account money movement settings (what the account may do: ACH deposit/withdrawal, journals, securities withdrawal, third-party transfers, full suspension) |
| **EsPortfolio** | 8082 | quotes: last trade, official closing price (EOD), previous close, daily bars, trading session (pre-market / regular / after-hours, America/New_York); execution of queued orders; ACH clearing with NACHA returns (R01…R10); balance, holds and `withdrawable`; model portfolios and rebalancing by the 5/25 rule |
| **EligibilityService** | 8083 | orders (`OrderStatus`) instead of synchronous execution: check → approval → `submit` (202 QUEUED); an ACH chain of 11 links; policies — rule parameters that can be overridden without code changes; transaction status listener |
| **AlertService** | 8084 | alerts: transfer received/sent/rejected, ACH return, transfer not arrived on time (SLA), large withdrawal, new bank relationship, change of contacts or settings, rebalancing required; delivery via channels from the IAM profile; SSE stream |
| **RabbitMQ** | 5672, UI 15672 (palm/palm) | exchanges `palm.commands` (commands), `palm.events` (events), `palm.dlx` (dead letters) |

**How an order flows.** `POST /api/transfers` or `/api/ach-transfers` creates a `DRAFT` → `POST /orders/{id}/eligibility`
(`ELIGIBLE`/`INELIGIBLE`) → `approve` if needed → `POST /orders/{id}/submit` with `Idempotency-Key`:
the re-check, the LOA reservation, the `QUEUED` status and the `OrderSubmitted` command are written **in one transaction**
(Transactional Outbox) → the relay publishes it to RabbitMQ → EsPortfolio executes it and sends
`TransactionStatusChanged` (`PENDING` → `SENT_TO_CLEARING` → `SETTLED` | `RETURNED` | `REJECTED`) →
EligibilityService moves the order to `PROCESSING` → `COMPLETED` / `REJECTED` / `RETURNED`; on failure it
returns the LOA (compensation). All consumers are idempotent (inbox table); poison messages go to the DLQ.

**Configuration on top of the code.** Rule thresholds and limits are `PolicyKey` values with a default in the code.
An administrator (IAM role `ADMIN`) overrides them in the database at the `GLOBAL`, `ACCOUNT_TYPE`,
`REGISTRATION_TYPE` level or for a specific `ACCOUNT`; the most specific one wins. `GET /api/policies/effective?accountId=5`
shows the value and where it comes from, for example `ach.withdrawal.approval-threshold = 2500 [REGISTRATION_TYPE=IRA_ROTH]`.
The monolith uses the values from the code — v1 behavior has not changed.
The second layer is the account settings in IAM (`/accounts/{id}/configuration`): the `JournalEntitlement` and `AchEntitlement` rules
read them as permissions.

**Rule chains.** A common base `RuleHandler<C extends RuleContext>` (Chain of Responsibility + Template Method)
serves both chains: the journal chain (`ValidationHandler`, 16 links in the service) and the ACH chain (`AchHandler`, 11 links:
account → status/KYC → settings → bank relationship (approved, in the owner's name) → amount → waiting period
for a new relationship → block after a return → daily limit → `withdrawable` → IRA (tax year, contribution limit,
distribution form) → approval → duplicate). IRA rules are shared by both chains (`IraRules`).

**Rebalancing.** An account can have a model portfolio (targets in %, cash buffer). After each
executed securities transfer EsPortfolio recalculates the drift: the tolerance band = the smaller of 5 p.p.
and 25 % of the target (5/25 rule). Leaving the band → `RebalanceEvaluated` event → `REBALANCE_REQUIRED` alert;
proposed trades: first sell overweight securities, then buy with cash, in whole units.

```bash
docker compose up -d --build
```

```bash
./scripts/seed-stocks.sh
```

```bash
./demo-microservices.sh
```

The seeder fetches real quotes and a month of daily bars from Yahoo Finance (the incomplete bar of the current
session is skipped so that `eodClose` is the official close). The demo checks 53 expectations:
the queue and status history, SLOA/LOA, four eyes, cancellation, bank linking via micro-deposits,
the waiting period, an ACH deposit with a hold, a withdrawal, an R01 return and the withdrawal block, policies,
a securities transfer with a rebalancing check, and alerts.

v3 tests (232 in total): domain 89 (including `AchChainTest`, `OrderStatusTest`), monolith 24 + 8,
IAM 31, EsPortfolio 50, EligibilityService 13, AlertService 17.

## Business window and demo clock

The broker executes money movements only on business days (excluding NYSE exchange holidays 2026–2027)
from 09:30 to 16:00 New York time; the 16:00 close is the end of day (EOD). This is modeled by
[`BusinessCalendar`](services/es-portfolio-service/src/main/java/com/palm/portfolio/ledger/BusinessCalendar.java):
an order that arrives outside the window gets a `PENDING` transaction with the reason `AWAITING_BUSINESS_HOURS`
and is executed at the next open
([`JournalSettlementScheduler`](services/es-portfolio-service/src/main/java/com/palm/portfolio/ledger/JournalSettlementScheduler.java)).
Settings: `palm.business-hours.*` (`enabled=false` — around the clock; the tests run this way).

To show waiting without real weekends, EsPortfolio uses
[`DemoClock`](services/es-portfolio-service/src/main/java/com/palm/portfolio/service/DemoClock.java) —
a clock with an offset that can be reset through the API:

| Request | What it does |
|---|---|
| `GET /api/portfolio/business-window` | whether the window is open, next open, close time, reason |
| `GET /api/portfolio/demo-clock` | current service time, real time, offset |
| `PUT /api/portfolio/demo-clock` | `{"preset":"WEEKEND"}` or `{"localDateTime":"…","zone":"…"}` |
| `DELETE /api/portfolio/demo-clock` | return to real time |

Presets: `REAL`, `WEEKEND`, `AFTER_CUTOFF`, `BEFORE_CUTOFF`, `HOLIDAY`, `MIDDAY`, `NEXT_OPEN`.
In the web client the clock switch in the header does the same.

## Postman

A collection of 90 requests grouped by service and scenario, and an environment for local runs:

- [postman/palm-transactions.postman_collection.json](postman/palm-transactions.postman_collection.json)
- [postman/palm-local.postman_environment.json](postman/palm-local.postman_environment.json)

Import: Postman → *Import* → both files → `palm-local` environment. Run order and explanations are
in [postman/README.md](postman/README.md); the collection is generated by the `python3 postman/generate.py` script.

## Report, UML and web client

- Report (RU and EN, with a title page and table of contents): [docs/report](docs/report).
- UML: [docs/UML.md](docs/UML.md) — components, classes of all patterns, sequences, states, ER, microservices.
- The web client is a separate repository `palm-transactions-web` (React 19, Vite), published as
  <https://github.com/solomonRei/palm-bank-fe>: `npm install && npm run dev`,
  then <http://localhost:5173> with the services running (`docker compose up -d --build`).

Full test run: `./mvnw clean verify` — 250 tests (domain 89, monolith 24 + 8, IAM 36,
EsPortfolio 61, EligibilityService 15, AlertService 17).
