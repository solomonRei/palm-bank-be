# UML diagrams

All diagrams are Mermaid sources (GitHub renders them directly; for the report they can be exported
with [mermaid.live](https://mermaid.live) or `npx @mermaid-js/mermaid-cli`). Class and method names
match the code in this repository.

Contents:
1. [Component diagram](#1-component-diagram)
2. Class diagrams of the nine patterns:
   [Builder](#21-builder) · [Factory Method](#22-factory-method) · [Prototype](#23-prototype) ·
   [Facade](#24-facade) · [Adapter](#25-adapter) · [Decorator](#26-decorator) ·
   [Strategy](#27-strategy) · [Chain of Responsibility](#28-chain-of-responsibility) · [Observer](#29-observer)
3. [Sequence: create and check a transfer](#3-sequence-diagram-create-and-check-a-transfer)
4. [Sequence: execute (simulation)](#4-sequence-diagram-execute-simulation)
5. [State diagram of a transfer request](#5-state-diagram)
6. [ER diagram](#6-er-diagram)

---

## 1. Component diagram

Maven modules = layers. Arrows are compile-time dependencies.

```mermaid
flowchart LR
    subgraph jar["jar (Spring Boot app, Flyway migrations, integration tests)"]
        APP[PalmTransactionsApplication]
    end
    subgraph api["api (REST controllers, DTOs, error handling, OpenAPI)"]
        C1[AccountController]
        C2[TransferController]
        C3[TemplateController]
        C4[AuditAndMetricsController]
        GEH[GlobalExceptionHandler]
    end
    subgraph service["service (application services, adapters, decorator, workflow, listeners)"]
        F[TransferEligibilityFacadeImpl]
        EX[TransferExecutionService]
        EV[EligibilityEvaluator]
        AD[DatabaseAccountAdapter / DemoExternalAccountAdapter]
        DEC[AccountMetricsDecorator]
        WF[TransferWorkflowCreator + processors]
        L[AuditListener / StatisticsListener]
    end
    subgraph domain["domain (model, rules, ports, service interfaces)"]
        M[TransferRequest, TransferTemplate, Account ...]
        R[EligibilityResult, chain handlers, strategies]
        P[AccountDataPort, AssetCatalog]
        E[TransferEventPublisher]
        I[TransferEligibilityFacade, TransferService ...]
    end
    subgraph persistence["persistence (JPA entities, repositories)"]
        ENT[AccountEntity, PositionEntity, TransferEntity ...]
        REPO[Repositories with locking queries]
    end
    subgraph common["common"]
        ERR[ErrorCode, BusinessException, AccountUtils]
    end
    DB[(H2 / PostgreSQL)]

    jar --> api & service
    api --> domain
    api --> common
    service --> domain & persistence & common
    persistence --> domain & common
    domain --> common
    REPO --> DB
```

The API depends only on interfaces from `domain` (`TransferEligibilityFacade`, `TransferService`,
...); implementations live in `service` and are wired by Spring in `jar`.

---

## 2.1 Builder

`domain/.../eligibility/EligibilityResult.java`

```mermaid
classDiagram
    class EligibilityResult {
        <<immutable>>
        -Long transferId
        -Decision decision
        -List~Reason~ reasons
        -List~Condition~ conditions
        -List~String~ checkedRules
        -AssetType assetType
        -String strategy
        -String stoppedAtRule
        -Instant checkedAt
        -String rulesVersion
        -EligibilityResult(Builder b)
        +builder()$ Builder
        +isEligible() boolean
        +isApprovalRequired() boolean
        +getReasons() List~Reason~
    }
    class Builder {
        +transferId(Long) Builder
        +addReason(ReasonCode, String, String) Builder
        +addCondition(ConditionCode, String, String) Builder
        +addCheckedRule(String) Builder
        +assetType(AssetType) Builder
        +strategy(String) Builder
        +stoppedAtRule(String) Builder
        +checkedAt(Instant) Builder
        +rulesVersion(String) Builder
        +build() EligibilityResult
    }
    class Reason {
        <<record>>
        code: ReasonCode
        message: String
        rule: String
    }
    class ValidationHandler
    class AssetEligibilityStrategy
    class EligibilityEvaluator

    EligibilityResult +-- Builder : nested
    Builder ..> EligibilityResult : creates
    EligibilityResult o-- Reason
    class Condition {
        <<record>>
        code: ConditionCode
        message: String
        rule: String
    }
    EligibilityResult o-- Condition
    EligibilityEvaluator ..> Builder : director (creates, calls build)
    ValidationHandler ..> Builder : adds reasons/rules
    AssetEligibilityStrategy ..> Builder : adds reasons/rules
```

`build()` checks mandatory fields (transferId, checkedAt, rulesVersion, at least one checked rule),
copies lists with `List.copyOf` and derives `decision` from the reasons. Conditions
(`APPROVAL_REQUIRED`) are kept only for a positive decision.

## 2.2 Factory Method

`service/.../workflow/*`

```mermaid
classDiagram
    class TransferWorkflowCreator {
        <<abstract>>
        #createProcessor()* TransferProcessor
        +assetType()* AssetType
        +execute(SettlementContext) SettlementReceipt
    }
    class CashWorkflowCreator {
        #createProcessor() TransferProcessor
        +assetType() AssetType
    }
    class SecurityWorkflowCreator {
        #createProcessor() TransferProcessor
        +assetType() AssetType
    }
    class TransferProcessor {
        <<interface>>
        +settle(SettlementContext) SettlementReceipt
        +name() String
    }
    class CashProcessor
    class SecurityProcessor
    class WorkflowCreatorRegistry {
        +forType(AssetType) TransferWorkflowCreator
    }
    class TransferExecutionService

    TransferWorkflowCreator <|-- CashWorkflowCreator
    TransferWorkflowCreator <|-- SecurityWorkflowCreator
    TransferProcessor <|.. CashProcessor
    TransferProcessor <|.. SecurityProcessor
    CashWorkflowCreator ..> CashProcessor : creates
    SecurityWorkflowCreator ..> SecurityProcessor : creates
    TransferWorkflowCreator ..> TransferProcessor : uses via interface
    WorkflowCreatorRegistry o-- TransferWorkflowCreator
    TransferExecutionService --> WorkflowCreatorRegistry
```

`execute()` is the common operation of the creator: it validates the context, calls the factory
method `createProcessor()` and works with the product only through `TransferProcessor`.

## 2.3 Prototype

`domain/.../model/TransferTemplate.java`, `service/.../TransferTemplateServiceImpl.java`

```mermaid
classDiagram
    class Prototype~T~ {
        <<interface>>
        +copy() T
    }
    class TransferTemplate {
        -Long id
        -String name
        -Long fromAccountId
        -Long toAccountId
        -String assetCode
        -BigDecimal quantity
        -List~String~ instructions
        -Long sourceTemplateId
        +copy() TransferTemplate
        +withReceiver(Long) TransferTemplate
        +withQuantity(BigDecimal) TransferTemplate
        +addInstruction(String) TransferTemplate
        +toTransferRequest(Instant) TransferRequest
    }
    class TransferRequest
    class TransferTemplateServiceImpl {
        +createTransferFromTemplate(Long, TemplateCopyRequest) TransferRequest
    }
    Prototype <|.. TransferTemplate
    TransferTemplate ..> TransferRequest : creates DRAFT
    TransferTemplateServiceImpl ..> TransferTemplate : original.copy()
```

The copy has `id = null`, its own `ArrayList` of instructions and remembers `sourceTemplateId`.

## 2.4 Facade

`domain/.../TransferEligibilityFacade.java`, `service/.../eligibility/TransferEligibilityFacadeImpl.java`

```mermaid
classDiagram
    class TransferController
    class TransferEligibilityFacade {
        <<interface>>
        +checkEligibility(Long) EligibilityResult
        +execute(Long, String) ExecutionOutcome
    }
    class TransferEligibilityFacadeImpl
    class TransferRepository
    class TransferMapper
    class AccountDataPort {
        <<interface>>
    }
    class EligibilityEvaluator
    class TransferEventPublisher
    class TransferExecutionService

    TransferController --> TransferEligibilityFacade
    TransferEligibilityFacade <|.. TransferEligibilityFacadeImpl
    TransferEligibilityFacadeImpl --> TransferRepository
    TransferEligibilityFacadeImpl --> TransferMapper
    TransferEligibilityFacadeImpl --> AccountDataPort
    TransferEligibilityFacadeImpl --> EligibilityEvaluator
    TransferEligibilityFacadeImpl --> TransferEventPublisher
    TransferEligibilityFacadeImpl --> TransferExecutionService
```

## 2.5 Adapter

`domain/.../port/AccountDataPort.java`, `service/.../source/*`

```mermaid
classDiagram
    class AccountDataPort {
        <<interface>>
        +findAccount(Long) Optional~AccountSnapshot~
        +sourceName() String
    }
    class DatabaseAccountAdapter {
        +findAccount(Long) Optional~AccountSnapshot~
    }
    class DemoExternalAccountAdapter {
        +findAccount(Long) Optional~AccountSnapshot~
        ~toExternalRef(Long)$ String
        ~toSnapshot(ExternalAccountDto) AccountSnapshot
    }
    class AccountRepository {
        +findWithPositionsById(Long) Optional~AccountEntity~
    }
    class DemoExternalAccountFeed {
        +lookup(String accountRef) Optional~ExternalAccountDto~
    }
    class ExternalAccountDto {
        <<record>>
        accountRef: "EXT-0000001"
        productCode: CUR|BRK|CST
        state: OPEN|BLOCKED|TERMINATED
        ccy: lower-case
        holdings: List~ExternalHoldingDto~
    }
    class AccountSnapshot {
        <<record>>
    }
    AccountDataPort <|.. DatabaseAccountAdapter
    AccountDataPort <|.. DemoExternalAccountAdapter
    DatabaseAccountAdapter --> AccountRepository : adaptee
    DemoExternalAccountAdapter --> DemoExternalAccountFeed : adaptee
    DemoExternalAccountFeed o-- ExternalAccountDto
    AccountDataPort ..> AccountSnapshot
```

Selected by `app.account-source` (`database` | `demo-external`) or the `demo-external` profile in
`AccountSourceConfig`.

## 2.6 Decorator

`service/.../source/AccountMetricsDecorator.java`

```mermaid
classDiagram
    class AccountDataPort {
        <<interface>>
        +findAccount(Long) Optional~AccountSnapshot~
        +sourceName() String
    }
    class AccountMetricsDecorator {
        -AccountDataPort delegate
        -AtomicLong calls, found, notFound, failures
        -AtomicLong totalNanos, maxNanos
        +findAccount(Long) Optional~AccountSnapshot~
        +snapshot() AccountSourceMetrics
    }
    class DatabaseAccountAdapter
    class DemoExternalAccountAdapter
    class AccountSourceConfig {
        +accountDataPort(...) AccountMetricsDecorator
    }
    AccountDataPort <|.. AccountMetricsDecorator
    AccountDataPort <|.. DatabaseAccountAdapter
    AccountDataPort <|.. DemoExternalAccountAdapter
    AccountMetricsDecorator o--> AccountDataPort : wraps (delegate)
    AccountSourceConfig ..> AccountMetricsDecorator : creates @Primary bean
```

## 2.7 Strategy

`domain/.../eligibility/strategy/*`

```mermaid
classDiagram
    class AssetEligibilityStrategy {
        <<interface>>
        +assetType() AssetType
        +evaluate(ValidationContext) void
        +name() String
    }
    class CashEligibilityStrategy {
        +MAX_CASH_AMOUNT$ BigDecimal
        +evaluate(ValidationContext) void
    }
    class SecurityEligibilityStrategy {
        +MAX_UNITS$ BigDecimal
        +evaluate(ValidationContext) void
    }
    class AssetStrategyResolver {
        -Map~AssetType, AssetEligibilityStrategy~ strategies
        +resolve(AssetType) AssetEligibilityStrategy
    }
    class EligibilityEvaluator {
        +evaluate(TransferRequest, AccountDataPort) EligibilityResult
    }
    AssetEligibilityStrategy <|.. CashEligibilityStrategy
    AssetEligibilityStrategy <|.. SecurityEligibilityStrategy
    AssetStrategyResolver o-- AssetEligibilityStrategy
    EligibilityEvaluator --> AssetStrategyResolver : context
```

Cash: currency compatible (no conversion), at most 2 decimals, limit 1 000 000, daily outgoing limit
per account type (via `TransferHistoryPort`), approval condition from 3 000.
Security: sender holds this identifier, whole units, limit 100 000 units, approval condition from 100 units.

## 2.8 Chain of Responsibility

`domain/.../eligibility/chain/*`, chain configured in `service/.../config/PatternConfig.validationChain()`

```mermaid
classDiagram
    class ValidationHandler {
        <<abstract>>
        -ValidationHandler next
        +linkWith(ValidationHandler) ValidationHandler
        +handle(ValidationContext) void
        #check(ValidationContext)* Outcome
        +name()* String
    }
    class Outcome {
        <<enumeration>>
        CONTINUE
        STOP
    }
    class AccountsExistHandler
    class DistinctAccountsHandler
    class AccountStatusHandler
    class PositiveAmountHandler
    class AssetKnownHandler
    class AssetActiveHandler
    class ReceiverSupportsAssetHandler
    class BalanceHandler
    class DuplicateTransferHandler
    class ValidationContext {
        +history() TransferHistoryPort
        +now() Instant
        +reject(ReasonCode, String, String)
        +sender() Optional~AccountSnapshot~
        +receiver() Optional~AccountSnapshot~
        +asset() Optional~Asset~
        +isStopped() boolean
    }
    ValidationHandler <|-- AccountsExistHandler
    ValidationHandler <|-- DistinctAccountsHandler
    ValidationHandler <|-- AccountStatusHandler
    ValidationHandler <|-- PositiveAmountHandler
    ValidationHandler <|-- AssetKnownHandler
    ValidationHandler <|-- AssetActiveHandler
    ValidationHandler <|-- ReceiverSupportsAssetHandler
    ValidationHandler <|-- BalanceHandler
    ValidationHandler <|-- DuplicateTransferHandler
    ValidationHandler o--> ValidationHandler : next
    ValidationHandler ..> ValidationContext
    ValidationHandler +-- Outcome
```

Order: `AccountsExist → DistinctAccounts → AccountStatus → PositiveAmount → AssetKnown →
AssetActive → ReceiverSupportsAsset → Balance → DuplicateTransfer`. `AssetActive` and
`DuplicateTransfer` were added later as new links only - no existing handler changed. Independent violations are all collected (`CONTINUE`); the chain
stops (`STOP`) only when an account is missing or the asset is unknown, because later rules depend
on that data.

## 2.9 Observer

`domain/.../event/*`, `service/.../listeners/*`

```mermaid
classDiagram
    class TransferEventPublisher {
        -List~TransferEventListener~ listeners
        +subscribe(TransferEventListener)
        +unsubscribe(TransferEventListener)
        +publish(TransferEvent)
    }
    class TransferEventListener {
        <<interface>>
        +onEvent(TransferEvent)
        +isCritical() boolean
        +name() String
    }
    class AuditListener {
        +isCritical() true
    }
    class StatisticsListener {
        +snapshot() TransferStatistics
    }
    class TransferEvent {
        <<record>>
        type: TransferEventType
        transferId: Long
        assetType: AssetType
        decision: Decision
        description: String
        occurredAt: Instant
    }
    class TransferEligibilityFacadeImpl
    class TransferExecutionService
    class TransferServiceImpl
    TransferEventListener <|.. AuditListener
    TransferEventListener <|.. StatisticsListener
    TransferEventPublisher o--> TransferEventListener : subscribers
    TransferEventPublisher ..> TransferEvent
    TransferEligibilityFacadeImpl --> TransferEventPublisher : publish
    TransferExecutionService --> TransferEventPublisher : publish
    TransferServiceImpl --> TransferEventPublisher : publish
    AuditListener --> AuditEventRepository
```

Subscription is explicit in `PatternConfig.transferEventPublisher(...)`. Events are delivered
synchronously inside the business transaction: a failure of the critical `AuditListener` rolls the
operation back (no change without audit), a failure of a non-critical listener is logged and counted.

---

## 3. Sequence diagram: create and check a transfer

```mermaid
sequenceDiagram
    actor Operator
    participant TC as TransferController
    participant TS as TransferServiceImpl
    participant F as TransferEligibilityFacadeImpl
    participant Repo as TransferRepository
    participant Ev as EligibilityEvaluator
    participant Ch as ValidationHandler chain
    participant Dec as AccountMetricsDecorator
    participant Ad as DatabaseAccountAdapter
    participant St as CashEligibilityStrategy
    participant B as EligibilityResult.Builder
    participant Pub as TransferEventPublisher
    participant Au as AuditListener
    participant Sl as StatisticsListener

    Operator->>TC: POST /api/transfers {1 -> 2, USD, 1000}
    TC->>TS: createTransfer(request)
    TS->>Repo: save(DRAFT)
    TS->>Pub: publish(TRANSFER_CREATED)
    Pub->>Au: onEvent (audit row)
    Pub->>Sl: onEvent (counter)
    TC-->>Operator: 201 {id, status: DRAFT}

    Operator->>TC: POST /api/transfers/{id}/eligibility
    TC->>F: checkEligibility(id)
    F->>Repo: findForUpdate(id)
    F->>Ev: evaluate(request, accountDataPort)
    Ev->>B: builder().transferId().rulesVersion().checkedAt()
    Ev->>Ch: handle(ctx)
    Ch->>Dec: findAccount(1), findAccount(2)
    Dec->>Ad: findAccount(...) (count + time)
    Ad-->>Dec: AccountSnapshot
    Dec-->>Ch: AccountSnapshot
    Ch->>B: addCheckedRule / addReason(INSUFFICIENT_FUNDS)
    Ev->>St: evaluate(ctx) (strategy chosen by asset type)
    St->>B: addCheckedRule(...)
    Ev->>B: build()
    B-->>F: EligibilityResult (INELIGIBLE)
    F->>F: transfer.applyEligibility(result) (DRAFT -> INELIGIBLE)
    F->>Pub: publish(ELIGIBILITY_CHECKED)
    Pub->>Au: onEvent (audit row in same transaction)
    Pub->>Sl: onEvent (statistics)
    F-->>TC: EligibilityResult
    TC-->>Operator: 200 {decision: INELIGIBLE, reasons, checkedRules, checkedAt}
```

## 4. Sequence diagram: execute (simulation)

```mermaid
sequenceDiagram
    actor Operator
    participant TC as TransferController
    participant F as TransferEligibilityFacadeImpl
    participant X as TransferExecutionService
    participant TR as TransferRepository
    participant PR as PositionRepository
    participant Ev as EligibilityEvaluator
    participant Reg as WorkflowCreatorRegistry
    participant Cr as CashWorkflowCreator
    participant Pr as CashProcessor
    participant Pub as TransferEventPublisher

    Operator->>TC: POST /api/transfers/{id}/execute (Idempotency-Key)
    TC->>F: execute(id, key)
    F->>X: execute(id, key)
    Note over X: @Transactional - one DB transaction
    X->>TR: findForUpdate(id)  (SELECT ... FOR UPDATE)
    alt status COMPLETED
        X-->>TC: replay (same key) or 409 TRANSFER_ALREADY_EXECUTED
    else status != ELIGIBLE
        X-->>TC: 409 TRANSFER_NOT_ELIGIBLE
    end
    alt approval required but missing
        X-->>TC: 409 APPROVAL_REQUIRED
    end
    X->>PR: findForUpdate(smaller account id), findForUpdate(other)
    X->>Ev: evaluate(request, DatabaseAccountAdapter)  (re-validation)
    alt no longer eligible
        X->>Pub: publish(EXECUTION_REJECTED)
        X-->>TC: executed=false -> 409, status INELIGIBLE, nothing moved
    else eligible
        X->>Reg: forType(CASH)
        Reg-->>X: CashWorkflowCreator
        X->>Cr: execute(ctx)
        Cr->>Cr: createProcessor()  (factory method)
        Cr->>Pr: settle(ctx)  (debit sender, credit receiver)
        X->>X: transfer.markCompleted(...)  (ELIGIBLE -> COMPLETED)
        X->>Pub: publish(TRANSFER_EXECUTED)  (audit in same tx)
        X-->>TC: executed=true
    end
    Note over X: commit: positions + status + audit together, or rollback of all
    TC-->>Operator: 200 / 409
```

## 5. State diagram

Encoded in `TransferStatus` and tested in `TransferStatusTest`.

```mermaid
stateDiagram-v2
    [*] --> DRAFT : POST /api/transfers<br/>or template copy
    DRAFT --> ELIGIBLE : check, no reasons
    DRAFT --> INELIGIBLE : check, reasons found
    INELIGIBLE --> ELIGIBLE : re-check after data changed
    INELIGIBLE --> INELIGIBLE : re-check
    ELIGIBLE --> ELIGIBLE : re-check
    ELIGIBLE --> INELIGIBLE : re-check / re-validation at execution failed
    ELIGIBLE --> COMPLETED : execute (simulation)<br/>large transfer: only after approve by 2nd operator
    COMPLETED --> [*]
    note right of COMPLETED
        terminal: never re-checked,
        never executed again (409)
    end note
```

## 6. ER diagram

Flyway migrations: `jar/src/main/resources/db/migration`.

```mermaid
erDiagram
    ASSET {
        varchar code PK
        varchar type "CASH | SECURITY"
        varchar name
        varchar currency
        int quantity_scale
        varchar status "ACTIVE | SUSPENDED"
    }
    ACCOUNT {
        bigint id PK
        varchar account_num UK
        varchar owner_alias
        varchar account_type "CURRENT | BROKERAGE | CUSTODY"
        varchar status "ACTIVE | FROZEN | CLOSED"
        varchar settlement_currency
        timestamptz created_at
        bigint version
    }
    ACCOUNT_POSITION {
        bigint id PK
        bigint account_id FK
        varchar asset_code FK
        numeric quantity "19,4  >= 0"
        bigint version
    }
    TRANSFER_REQUEST {
        bigint id PK
        bigint from_account_id
        bigint to_account_id
        varchar asset_code
        numeric quantity "19,4"
        varchar status
        bigint template_id
        varchar created_by
        boolean approval_required
        varchar approved_by
        timestamptz approved_at
        varchar last_decision
        timestamptz last_checked_at
        varchar rules_version
        timestamptz executed_at
        varchar execution_key
        bigint version
    }
    TRANSFER_REASON {
        bigint transfer_id PK, FK
        int idx PK
        varchar code
        varchar message
        varchar rule_name
    }
    TRANSFER_INSTRUCTION {
        bigint transfer_id PK, FK
        int idx PK
        varchar instruction
    }
    TRANSFER_TEMPLATE {
        bigint id PK
        varchar name
        bigint from_account_id
        bigint to_account_id
        varchar asset_code
        numeric quantity
    }
    TEMPLATE_INSTRUCTION {
        bigint template_id PK, FK
        int idx PK
        varchar instruction
    }
    AUDIT_EVENT {
        bigint id PK
        varchar action
        bigint transfer_id
        timestamptz occurred_at
        varchar description
    }
    ACCOUNT ||--o{ ACCOUNT_POSITION : holds
    ASSET ||--o{ ACCOUNT_POSITION : "of asset"
    TRANSFER_REQUEST ||--o{ TRANSFER_REASON : "last result"
    TRANSFER_REQUEST ||--o{ TRANSFER_INSTRUCTION : has
    TRANSFER_TEMPLATE ||--o{ TEMPLATE_INSTRUCTION : has
    TRANSFER_TEMPLATE |o..o{ TRANSFER_REQUEST : "copied into"
    TRANSFER_REQUEST |o..o{ AUDIT_EVENT : "audited by"
```

## 6. Microservices (v2)

### 6.1 Component diagram

```mermaid
flowchart LR
    client([Operator / Swagger / demo-microservices.sh])
    subgraph EL["EligibilityService :8083"]
        api[TransferController] --> facade[TransferService<br/>Facade]
        api --> saga[ExecutionOrchestrator]
        facade --> eval[EligibilityEvaluator]
        saga --> eval
        eval --> chain[Chain of Responsibility<br/>15 handlers]
        eval --> strat[Cash / Security Strategy]
        chain -. ports .-> ra[RemoteAccountAdapter]
        chain -. ports .-> rc[RemoteAssetCatalog]
        chain -. ports .-> au[IamAuthorizationAdapter]
        chain -. ports .-> hist[TransferHistoryAdapter]
        facade --> pub[TransferEventPublisher<br/>Observer]
        pub --> audit[(eligibility DB)]
        hist --> audit
    end
    subgraph IAM["IAM :8081"]
        iamapi[accounts · parties · authorizations · users] --> iamdb[(iam DB)]
    end
    subgraph PF["EsPortfolio :8082"]
        pfapi[assets · positions · settlements · valuation] --> pfdb[(portfolio DB)]
    end
    client --> api
    ra -->|GET account| iamapi
    ra -->|GET positions| pfapi
    rc -->|GET asset + price| pfapi
    au -->|GET authorizations?activeAt| iamapi
    facade -->|GET user roles| iamapi
    saga -->|consume / release LOA| iamapi
    saga -->|POST settlement| pfapi
    yahoo([Yahoo Finance]) -. seed-stocks.sh .-> pfapi
```

### 6.2 Sequence: execution saga with a one-time LOA

```mermaid
sequenceDiagram
    participant C as Client
    participant E as EligibilityService
    participant I as IAM
    participant P as EsPortfolio
    C->>E: POST /transfers/{id}/execute (Idempotency-Key)
    E->>E: SELECT ... FOR UPDATE (transfer)
    alt already COMPLETED
        E-->>C: same key: 200 replayed / other key: 409
    end
    E->>I: GET account (sender, receiver), authorizations
    E->>P: GET positions, asset
    E->>E: chain + strategy (re-check)
    alt INELIGIBLE / documents missing / approval missing
        E-->>C: 409 (INELIGIBLE, DOCUMENT_REQUIRED, APPROVAL_REQUIRED)
    end
    E->>I: POST /authorizations/{loa}/consume {TR-id}
    E->>P: POST /settlements {TR-id, category}
    alt settlement refused (INSUFFICIENT_FUNDS)
        P-->>E: 409
        E->>I: POST /authorizations/{loa}/release {TR-id}
        E-->>C: 409 executed=false, transfer INELIGIBLE
    else settled
        P-->>E: 201 receipt
        E->>E: COMPLETED + audit (same transaction)
        E-->>C: 200 executed=true
    end
```

### 6.3 New domain types

```mermaid
classDiagram
    class AccountSnapshot {
        id, type, status, holdings
        profile: AccountProfile
    }
    class AccountProfile {
        registrationType: RegistrationType
        owners: List~AccountOwner~
        restrictions: Set~String~
        openedAt
        isFirstPartyTo(other) boolean
    }
    class AuthorizationPort {
        <<interface>>
        findActive(accountId, at) List~TransferAuthorization~
    }
    class TransferAuthorization {
        type: LOA | SLOA | IRA_DISTRIBUTION_FORM
        payeeAccountId, assetCode, maxAmount
        signedByAllOwners, medallionGuaranteed
        covers(payee, asset, qty)
    }
    class EligibilityResult {
        reasons, conditions, warnings
        category: TransferCategory
        authorization: AuthorizationRef
        getMissingDocuments()
    }
    AccountSnapshot --> AccountProfile
    AuthorizationPort --> TransferAuthorization
    IraRulesHandler ..> AccountProfile
    ThirdPartyAuthorizationHandler ..> AuthorizationPort
    IraRulesHandler ..> EligibilityResult
    ThirdPartyAuthorizationHandler ..> EligibilityResult
```

## 7. v3: orders, queue, ACH, alerts

### 7.1 Components and RabbitMQ topology

```mermaid
flowchart LR
    op([Operator / demo-microservices.sh])
    subgraph EL["EligibilityService :8083"]
        oc[OrderController] --> os[OrderService<br/>Facade]
        os --> je[EligibilityEvaluator<br/>journal chain]
        os --> ae[AchEvaluator<br/>ACH chain]
        je & ae --> pol[PolicyService<br/>layered policies]
        os --> ob[(transfer_order<br/>order_status_history<br/>outbox / inbox)]
        tl[TransactionStatusListener] --> ob
    end
    subgraph PF["EsPortfolio :8082"]
        ol[OrderListener] --> led[(ledger: transactions,<br/>positions, holds)]
        clr[AchClearing @Scheduled] --> led
        rb[RebalanceListener<br/>5/25 bands] --> led
        mk[Market: quotes, bars, EOD]
    end
    subgraph IAM["IAM :8081"]
        prof[profiles · bank relationships · configuration]
    end
    subgraph AL["AlertService :8084"]
        ar[AlertRuleRegistry] --> adb[(alerts, deliveries)]
        sla[SLA tracker]
    end
    subgraph MQ["RabbitMQ"]
        cmd{{palm.commands<br/>direct}}
        evt{{palm.events<br/>topic}}
        dlx{{palm.dlx}}
        q1[[portfolio.orders]]
        q2[[eligibility.transactions]]
        q3[[portfolio.rebalance]]
        q4[[alerts.events]]
    end
    op --> oc
    ae -. bank link, config .-> prof
    ae -. cash, withdrawable .-> PF
    ob -- relay: OrderSubmitted --> cmd -- order.submit --> q1 --> ol
    ob -- relay: OrderStatusChanged --> evt
    led -- relay: TransactionStatusChanged --> evt
    evt -- transaction.# --> q2 --> tl
    evt -- transaction.settled --> q3 --> rb
    rb -- RebalanceEvaluated --> evt
    prof -- BankRelationshipChanged, ProfileChanged,<br/>AccountConfigurationChanged --> evt
    evt -- "#" --> q4 --> ar
    q1 & q2 & q3 & q4 -. after 3 attempts .-> dlx
    ar -. contacts, muted types .-> prof
```

### 7.2 Order state machine (`OrderStatus`)

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> ELIGIBLE: check
    DRAFT --> INELIGIBLE: check
    ELIGIBLE --> ELIGIBLE: re-check
    ELIGIBLE --> INELIGIBLE: re-check
    INELIGIBLE --> ELIGIBLE: re-check
    ELIGIBLE --> QUEUED: submit (202)
    DRAFT --> CANCELED: cancel
    ELIGIBLE --> CANCELED: cancel
    INELIGIBLE --> CANCELED: cancel
    QUEUED --> PROCESSING: tx PENDING / SENT_TO_CLEARING
    QUEUED --> COMPLETED: tx SETTLED
    PROCESSING --> COMPLETED: tx SETTLED
    QUEUED --> REJECTED: tx REJECTED
    PROCESSING --> REJECTED: tx REJECTED / RETURNED
    QUEUED --> FAILED: tx FAILED
    PROCESSING --> FAILED: tx FAILED
    COMPLETED --> RETURNED: late ACH return
    REJECTED --> [*]
    RETURNED --> [*]
    CANCELED --> [*]
    FAILED --> [*]
```

### 7.3 Transaction state machine (`TransactionStatus`, EsPortfolio)

```mermaid
stateDiagram-v2
    [*] --> PENDING: OrderSubmitted
    PENDING --> SETTLED: journal (same DB transaction)
    PENDING --> REJECTED: INSUFFICIENT_FUNDS / INSUFFICIENT_WITHDRAWABLE / ASSET_NOT_TRANSFERABLE
    PENDING --> SENT_TO_CLEARING: ACH (withdrawal: cash reserved)
    SENT_TO_CLEARING --> SETTLED: clearing done (deposit: hold until release)
    SENT_TO_CLEARING --> RETURNED: NACHA R01 / R02 / R03 / R04 / R10
    PENDING --> FAILED: technical error
```

### 7.4 Sequence: ACH deposit through the queue

```mermaid
sequenceDiagram
    autonumber
    actor Op as Operator
    participant EL as EligibilityService
    participant IAM
    participant PF as EsPortfolio
    participant MQ as RabbitMQ
    participant AL as AlertService
    Op->>EL: POST /ach-transfers {accountId, bankRelationshipId, INCOMING, 500.34}
    Op->>EL: POST /orders/{id}/eligibility
    EL->>IAM: account + configuration, bank relationship
    EL->>PF: cash / withdrawable (withdrawals only)
    EL-->>Op: ELIGIBLE (ACH chain, 11 rules)
    Op->>EL: POST /orders/{id}/submit (Idempotency-Key)
    Note over EL: one DB transaction: re-check, QUEUED,<br/>outbox: OrderSubmitted + OrderStatusChanged
    EL-->>Op: 202 QUEUED
    EL->>MQ: relay publishes (publisher confirms)
    MQ->>PF: portfolio.orders: OrderSubmitted
    Note over PF: inbox dedup, transaction PENDING -> SENT_TO_CLEARING
    PF->>MQ: TransactionStatusChanged (outbox)
    MQ->>EL: QUEUED -> PROCESSING
    Note over PF: ~15 s later the clearing job settles:<br/>cash credited, hold until release
    PF->>MQ: TransactionStatusChanged SETTLED
    MQ->>EL: PROCESSING -> COMPLETED, OrderStatusChanged
    MQ->>AL: TRANSFER_RECEIVED (deliver via IAM contacts)
```

### 7.5 Classes: generic chain and policies

```mermaid
classDiagram
    class RuleContext {
        <<interface>>
        +result() EligibilityResult.Builder
        +stop(rule)
        +isStopped() boolean
    }
    class RuleHandler~C~ {
        <<abstract>>
        +linkWith(next) RuleHandler~C~
        +handle(ctx) final
        #check(ctx) Outcome
        +name() String
    }
    class ValidationHandler
    class AchHandler
    class ValidationContext
    class AchContext
    class Policies {
        <<interface>>
        +value(PolicyKey, AccountSnapshot) BigDecimal
        DEFAULTS$
    }
    class PolicyKey {
        <<enumeration>>
        key, codeDefault, byAccountType
    }
    class PolicyService {
        ACCOUNT > REGISTRATION_TYPE > ACCOUNT_TYPE > GLOBAL > code
    }
    RuleHandler <|-- ValidationHandler
    RuleHandler <|-- AchHandler
    RuleContext <|.. ValidationContext
    RuleContext <|.. AchContext
    ValidationHandler ..> ValidationContext
    AchHandler ..> AchContext
    Policies <|.. PolicyService
    ValidationContext --> Policies
    AchContext --> Policies
    Policies ..> PolicyKey
```
