package com.palm.eligibility;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.eligibility.client.IamClient;
import com.palm.eligibility.client.PortfolioClient;
import com.palm.eligibility.client.dto.IamDtos.AccountInfo;
import com.palm.eligibility.client.dto.IamDtos.Authorization;
import com.palm.eligibility.client.dto.IamDtos.BankRelationship;
import com.palm.eligibility.client.dto.IamDtos.Configuration;
import com.palm.eligibility.client.dto.IamDtos.Owner;
import com.palm.eligibility.client.dto.IamDtos.User;
import com.palm.eligibility.client.dto.PortfolioDtos.Asset;
import com.palm.eligibility.client.dto.PortfolioDtos.CashBalance;
import com.palm.eligibility.client.dto.PortfolioDtos.Position;
import com.palm.eligibility.messaging.TransactionStatusListener;
import com.palm.eligibility.service.ServiceException;
import com.palm.messaging.contract.Contracts.TransactionStatusChanged;
import com.palm.messaging.outbox.OutboxMessage;
import com.palm.messaging.outbox.OutboxRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * EligibilityService v3 with IAM and EsPortfolio replaced by Mockito stubs that answer like the real
 * services (contracts in docs/v3-money-movement.md). RabbitMQ is not started: the tests read the
 * outbox table and call the transaction listener directly.
 */
@SpringBootTest
@AutoConfigureMockMvc
class EligibilityServiceIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    OutboxRepository outbox;
    @Autowired
    TransactionStatusListener listener;
    @Autowired
    TransactionTemplate tx;
    @MockBean
    IamClient iam;
    @MockBean
    PortfolioClient portfolio;

    final Map<Long, AccountInfo> accounts = new HashMap<>();
    final Map<Long, List<Authorization>> authorizations = new HashMap<>();
    final Map<Long, BankRelationship> banks = new HashMap<>();
    final Map<Long, CashBalance> cash = new HashMap<>();

    static Owner owner(long id, String alias, String role, LocalDate dob) {
        return new Owner(id, alias, "PERSON", role, dob, "VERIFIED");
    }

    static final Owner A = owner(1, "Client-A", "PRIMARY", LocalDate.of(1985, 3, 10));
    static final Owner B = owner(2, "Client-B", "PRIMARY", LocalDate.of(1990, 11, 20));
    static final Owner D = owner(4, "Client-D", "PRIMARY", LocalDate.of(2001, 2, 14));
    static final Configuration ALL = new Configuration(true, true, true, true, true, true, false);

    void account(long id, String type, String reg, List<Owner> owners, Configuration config) {
        accounts.put(id, new AccountInfo(id, "MD" + id, type, reg, "ACTIVE", "USD", LocalDate.of(2020, 1, 1), owners,
                List.of(), config));
    }

    void bank(long id, long account, String status, boolean nameMatches, Duration approvedAgo) {
        banks.put(id, new BankRelationship(id, account, status, "Owner", nameMatches, "Demo Federal Bank", "011000015",
                String.valueOf(6700 + id), "CHECKING", "Main", Instant.now().minus(Duration.ofDays(90)),
                approvedAgo == null ? null : Instant.now().minus(approvedAgo)));
    }

    void cash(long account, String total, String withdrawable) {
        cash.put(account, new CashBalance("USD", new BigDecimal(total), new BigDecimal(withdrawable), BigDecimal.ZERO,
                BigDecimal.ZERO, List.of()));
    }

    @BeforeEach
    void stubs() {
        account(1, "BROKERAGE", "INDIVIDUAL", List.of(A), ALL);
        account(2, "BROKERAGE", "INDIVIDUAL", List.of(B), ALL);
        account(3, "BROKERAGE", "INDIVIDUAL", List.of(A), ALL);
        account(7, "BROKERAGE", "INDIVIDUAL", List.of(D), ALL);
        account(9, "BROKERAGE", "INDIVIDUAL", List.of(B), new Configuration(true, false, true, true, true, true, false));
        account(15, "BROKERAGE", "IRA_TRADITIONAL", List.of(D), ALL);
        authorizations.put(1L, List.of(new Authorization(1L, 1L, "SLOA", 2L, "USD", new BigDecimal("1000"),
                Instant.parse("2026-01-01T00:00:00Z"), null, "ADA_APPROVED", true, false, null, null)));
        authorizations.put(3L, List.of(new Authorization(2L, 3L, "LOA", 2L, null, new BigDecimal("50000"),
                Instant.parse("2026-01-01T00:00:00Z"), null, "ADA_APPROVED", true, false, null, null)));
        bank(1, 1, "APPROVED", true, Duration.ofDays(90));
        bank(2, 3, "APPROVED", true, Duration.ofDays(2));
        bank(5, 2, "PENDING", true, null);
        bank(9, 9, "APPROVED", true, Duration.ofDays(90));
        bank(7, 7, "APPROVED", true, Duration.ofDays(90));
        cash(1, "50000", "50000");
        cash(3, "50000", "50000");
        cash(7, "5000", "1200");
        cash(9, "5000", "5000");

        when(iam.findAccount(anyLong())).thenAnswer(i -> Optional.ofNullable(accounts.get(i.<Long>getArgument(0))));
        when(iam.activeAuthorizations(anyLong(), any())).thenAnswer(i -> authorizations.getOrDefault(i.<Long>getArgument(0), List.of()));
        when(iam.findBankRelationship(anyLong())).thenAnswer(i -> Optional.ofNullable(banks.get(i.<Long>getArgument(0))));
        when(iam.findUser("ho-victor")).thenReturn(Optional.of(new User("ho-victor", "Victor", List.of("HO"), true, null, null)));
        when(iam.findUser("fa-anna")).thenReturn(Optional.of(new User("fa-anna", "Anna", List.of("FA"), true, "ho-helen", null)));
        when(iam.findUser("ho-helen")).thenReturn(Optional.of(new User("ho-helen", "Helen", List.of("HO"), true, null, null)));
        when(iam.findUser("client-a")).thenReturn(Optional.of(new User("client-a", "Client A", List.of("CLIENT"), true, null, 1L)));
        when(iam.visibleAccounts("fa-anna")).thenReturn(java.util.stream.LongStream.rangeClosed(1, 20).boxed().toList());
        when(iam.visibleAccounts("client-a")).thenReturn(List.of(1L, 3L));
        when(portfolio.findAsset("USD")).thenReturn(Optional.of(
                new Asset("USD", "CASH", "US Dollar", "USD", 2, "ACTIVE", BigDecimal.ONE, null)));
        when(portfolio.positions(anyLong())).thenAnswer(i -> List.of(
                new Position("USD", "CASH", new BigDecimal("50000"), BigDecimal.ONE, new BigDecimal("50000"), "USD")));
        when(portfolio.cash(anyLong())).thenAnswer(i -> Optional.ofNullable(cash.get(i.<Long>getArgument(0)))
                .map(List::of).orElse(List.of()));
    }

    // ---------------------------------------------------------------- journals -> queue

    @Test
    @DisplayName("Submit: 202 QUEUED, OrderSubmitted + OrderStatusChanged in the outbox; replay and second key")
    void submitQueues() throws Exception {
        long id = create(1, 2, "500", "fa-anna");
        JsonNode check = postJson("/api/orders/" + id + "/eligibility", null, 200);
        assertThat(check.get("decision").asText()).isEqualTo("ELIGIBLE");
        assertThat(check.at("/authorization/type").asText()).isEqualTo("SLOA");

        JsonNode submit = submit(id, "k-1", 202);
        assertThat(submit.at("/order/status").asText()).isEqualTo("QUEUED");
        assertThat(submit.at("/order/orderRef").asText()).isEqualTo("ORD-" + id);
        assertThat(submit.at("/order/orderType").asText()).isEqualTo("JOURNAL_CASH");
        assertThat(outboxTypes("ORD-" + id)).containsExactly("OrderStatusChanged", "OrderSubmitted", "OrderStatusChanged");
        OutboxMessage command = outbox(("ORD-" + id), "OrderSubmitted").get(0);
        assertThat(command.getExchange()).isEqualTo("palm.commands");
        assertThat(command.getRoutingKey()).isEqualTo("order.submit");
        verify(iam, never()).consume(anyLong(), anyString());

        assertThat(submit(id, "k-1", 202).get("replayed").asBoolean()).isTrue();
        assertThat(submit(id, "k-2", 409).get("code").asText()).isEqualTo("TRANSFER_ALREADY_EXECUTED");
        assertThat(outbox("ORD-" + id, "OrderSubmitted")).hasSize(1);
        assertThat(postJson("/api/orders/" + id + "/cancel", "{\"canceledBy\":\"fa-anna\"}", 409)
                .get("code").asText()).isEqualTo("ORDER_NOT_CANCELABLE");
    }

    @Test
    @DisplayName("Transaction events move the order: PENDING -> PROCESSING, SETTLED -> COMPLETED; history kept")
    void transactionEventsComplete() throws Exception {
        long id = queued(1, 3, "60");
        transaction(id, 501L, "PENDING", null);
        assertThat(order(id).get("status").asText()).isEqualTo("PROCESSING");
        transaction(id, 501L, "SETTLED", null);
        JsonNode o = order(id);
        assertThat(o.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(o.get("transactionId").asLong()).isEqualTo(501L);
        assertThat(o.get("statusHistory")).extracting(n -> n.get("to").asText())
                .containsExactly("DRAFT", "ELIGIBLE", "QUEUED", "PROCESSING", "COMPLETED");
        transaction(id, 501L, "PENDING", null); // stale event after completion is ignored
        assertThat(order(id).get("status").asText()).isEqualTo("COMPLETED");
    }

    @Test
    @DisplayName("LOA consumed at submission; ledger refusal -> REJECTED and LOA released (compensation)")
    void rejectionReleasesLoa() throws Exception {
        long id = create(3, 2, "1001", "fa-anna");
        postJson("/api/orders/" + id + "/eligibility", null, 200);
        submit(id, "k-loa", 202);
        verify(iam).consume(2L, "ORD-" + id);
        transaction(id, 777L, "REJECTED", "INSUFFICIENT_FUNDS");
        JsonNode o = order(id);
        assertThat(o.get("status").asText()).isEqualTo("REJECTED");
        assertThat(o.get("reasonCode").asText()).isEqualTo("INSUFFICIENT_FUNDS");
        verify(iam).release(2L, "ORD-" + id);
    }

    @Test
    @DisplayName("Missing LOA: INELIGIBLE (DOCUMENT_REQUIRED); pending ADA is shown; only HO can override; override → ELIGIBLE")
    void documentRequired() throws Exception {
        long id = create(7, 2, "100", "fa-anna");
        when(iam.authorizations(7L)).thenReturn(List.of(new Authorization(55L, 7L, "LOA", 2L, null, null,
                Instant.parse("2026-01-01T00:00:00Z"), null, "ADA_PENDING", true, false, null, "fa-anna")));
        JsonNode check = postJson("/api/orders/" + id + "/eligibility", null, 200);
        assertThat(check.get("decision").asText()).isEqualTo("INELIGIBLE");
        assertThat(check.get("reasons").get(0).get("code").asText()).isEqualTo("DOCUMENT_REQUIRED");
        assertThat(check.get("reasons").get(0).get("message").asText()).startsWith("LOA_REQUIRED: ")
                .contains("LOA #55 is waiting for ADA review");
        assertThat(check.get("missingDocuments").get(0).asText()).isEqualTo("LOA_REQUIRED");
        assertThat(check.at("/documents/0/status").asText()).isEqualTo("PENDING_ADA");
        assertThat(check.at("/documents/0/pendingAuthorizationId").asLong()).isEqualTo(55L);
        assertThat(submit(id, "k-doc", 409).get("code").asText()).isEqualTo("TRANSFER_NOT_ELIGIBLE");

        String body = "{\"conditionCode\":\"LOA_REQUIRED\",\"reason\":\"Signed LOA received by fax\",\"grantedBy\":\"fa-anna\"}";
        assertThat(postJson("/api/orders/" + id + "/document-overrides", body, 403).get("code").asText()).isEqualTo("HO_REQUIRED");
        assertThat(postJson("/api/orders/" + id + "/document-overrides",
                "{\"conditionCode\":\"APPROVAL_REQUIRED\",\"reason\":\"x\",\"grantedBy\":\"ho-helen\"}", 400)
                .get("code").asText()).isEqualTo("NOT_A_DOCUMENT_CONDITION");
        JsonNode order = postJson("/api/orders/" + id + "/document-overrides", body.replace("fa-anna", "ho-helen"), 200);
        assertThat(order.get("status").asText()).isEqualTo("ELIGIBLE");
        assertThat(order.at("/lastEligibility/warnings/0/code").asText()).isEqualTo("DOCUMENT_OVERRIDDEN");
        assertThat(order.at("/lastEligibility/documents/0/status").asText()).isEqualTo("OVERRIDDEN");
        assertThat(order.at("/lastEligibility/documents/0/overriddenBy").asText()).isEqualTo("ho-helen");
        assertThat(order.at("/documentOverrides/0/conditionCode").asText()).isEqualTo("LOA_REQUIRED");
        assertThat(order.get("audit").toString()).contains("LOA_REQUIRED overridden by ho-helen");

        long overrideId = order.at("/documentOverrides/0/id").asLong();
        mvc.perform(delete("/api/orders/" + id + "/document-overrides/" + overrideId + "?revokedBy=ho-helen"))
                .andExpect(status().isOk());
        assertThat(postJson("/api/orders/" + id + "/eligibility", null, 200).get("decision").asText()).isEqualTo("INELIGIBLE");
        assertThat(outbox("ORD-" + id, "OrderSubmitted")).isEmpty();
    }

    @Test
    @DisplayName("Impersonation: X-User + X-Impersonate; creator recorded; HO cannot approve an order they created as someone else")
    void impersonation() throws Exception {
        String journal = "{\"fromAccountId\":1,\"toAccountId\":3,\"assetCode\":\"USD\",\"quantity\":4000}";
        // client-a may move money from own account 1, not from 7
        mvc.perform(post("/api/transfers").header("X-User", "ho-helen").header("X-Impersonate", "client-a")
                        .contentType(MediaType.APPLICATION_JSON).content(journal.replace("\"fromAccountId\":1", "\"fromAccountId\":7")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCOUNT_ACCESS_DENIED"));
        String created = mvc.perform(post("/api/transfers").header("X-User", "ho-helen").header("X-Impersonate", "client-a")
                        .header("X-Correlation-Id", "trace-1").contentType(MediaType.APPLICATION_JSON).content(journal))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Correlation-Id", "trace-1"))
                .andExpect(jsonPath("$.createdBy").value("client-a"))
                .andExpect(jsonPath("$.impersonatedBy").value("ho-helen"))
                .andReturn().getResponse().getContentAsString();
        long id = new com.fasterxml.jackson.databind.ObjectMapper().readTree(created).get("id").asLong();
        mvc.perform(post("/api/orders/" + id + "/eligibility").header("X-User", "ho-helen").header("X-Impersonate", "client-a")
                        .header("X-Correlation-Id", "trace-2"))
                .andExpect(status().isOk());
        // the impersonator may not approve; another HO may
        mvc.perform(post("/api/orders/" + id + "/approve").header("X-User", "ho-helen").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FOUR_EYES_VIOLATION"));
        mvc.perform(post("/api/orders/" + id + "/approve").header("X-User", "ho-victor").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.approvedBy").value("ho-victor"));
        // a denied impersonation is rejected before anything happens
        org.mockito.Mockito.doThrow(new com.palm.eligibility.client.RemoteServiceException("IAM", 403, "IMPERSONATION_DENIED", "no"))
                .when(iam).checkImpersonation("fa-anna", "ho-helen");
        mvc.perform(get("/api/orders").header("X-User", "fa-anna").header("X-Impersonate", "ho-helen"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("IMPERSONATION_DENIED"));
        // client-a sees only orders touching accounts 1 and 3
        mvc.perform(get("/api/orders").header("X-User", "client-a")).andExpect(jsonPath("$[*].id", org.hamcrest.Matchers.hasItem((int) id)));
        // the outbox event carries the trace and the actor
        assertThat(outbox("ORD-" + id, "OrderStatusChanged")).singleElement()
                .satisfies(m -> assertThat(m.getBody()).contains("\"traceId\":\"trace-2\"").contains("\"actor\":\"ho-helen>client-a\""));
    }

    @Test
    @DisplayName("Approval: only an IAM APPROVER, never the creator; old /transfers paths still work")
    void approval() throws Exception {
        long id = create(1, 3, "4000", "ho-victor");
        JsonNode check = postJson("/api/transfers/" + id + "/eligibility", null, 200);
        assertThat(check.get("approvalRequired").asBoolean()).isTrue();
        assertThat(execute(id, "k-a", 409).get("code").asText()).isEqualTo("APPROVAL_REQUIRED");
        assertThat(postJson("/api/transfers/" + id + "/approve", "{\"approvedBy\":\"fa-anna\"}", 403)
                .get("code").asText()).isEqualTo("APPROVER_NOT_AUTHORIZED");
        assertThat(postJson("/api/transfers/" + id + "/approve", "{\"approvedBy\":\"ho-victor\"}", 409)
                .get("code").asText()).isEqualTo("FOUR_EYES_VIOLATION");

        long id2 = create(1, 3, "4100", "fa-anna");
        postJson("/api/transfers/" + id2 + "/eligibility", null, 200);
        postJson("/api/transfers/" + id2 + "/approve", "{\"approvedBy\":\"ho-victor\"}", 200);
        assertThat(execute(id2, "k-b", 202).at("/order/approvedBy").asText()).isEqualTo("ho-victor");
    }

    @Test
    @DisplayName("IRA contributions count from submission on, per person (limit 7 500 in 2026)")
    void iraContributionLimit() throws Exception {
        for (String amount : List.of("2000", "2100", "2200")) {
            long id = create(7, 15, amount, "fa-anna");
            JsonNode check = postJson("/api/orders/" + id + "/eligibility", null, 200);
            assertThat(check.get("category").asText()).isEqualTo("IRA_CONTRIBUTION");
            submit(id, "k-ira-" + amount, 202);
        }
        long over = create(7, 15, "1300", "fa-anna"); // 6 300 queued + 1 300 = 7 600
        JsonNode check = postJson("/api/orders/" + over + "/eligibility", null, 200);
        assertThat(check.get("decision").asText()).isEqualTo("INELIGIBLE");
        assertThat(check.at("/reasons/0/code").asText()).isEqualTo("IRA_CONTRIBUTION_LIMIT_EXCEEDED");
    }

    @Test
    @DisplayName("IAM unavailable: 503 DEPENDENCY_UNAVAILABLE, order stays DRAFT")
    void dependencyUnavailable() throws Exception {
        long id = create(1, 2, "10", "fa-anna");
        doThrow(ServiceException.dependencyUnavailable("IAM", "connection refused")).when(iam).findAccount(anyLong());
        assertThat(postJson("/api/orders/" + id + "/eligibility", null, 503).get("code").asText())
                .isEqualTo("DEPENDENCY_UNAVAILABLE");
        assertThat(order(id).get("status").asText()).isEqualTo("DRAFT");
    }

    @Test
    @DisplayName("Dry run decides without storing; cancel a DRAFT")
    void dryRunAndCancel() throws Exception {
        int before = getJson("/api/orders").size();
        JsonNode r = postJson("/api/eligibility/check",
                "{\"fromAccountId\":7,\"toAccountId\":15,\"assetCode\":\"USD\",\"quantity\":9000}", 200);
        assertThat(r.get("decision").asText()).isEqualTo("INELIGIBLE");
        assertThat(getJson("/api/orders").size()).isEqualTo(before);

        long id = create(1, 2, "11", "fa-anna");
        assertThat(postJson("/api/orders/" + id + "/cancel", "{\"canceledBy\":\"fa-anna\"}", 200)
                .get("status").asText()).isEqualTo("CANCELED");
        assertThat(postJson("/api/orders/" + id + "/eligibility", null, 409).get("code").asText())
                .isEqualTo("ORDER_NOT_CHECKABLE");
    }

    @Test
    @DisplayName("Two concurrent submissions with different keys: one is queued, the other gets 409")
    void concurrentSubmit() throws Exception {
        long id = create(1, 3, "50", "fa-anna");
        postJson("/api/orders/" + id + "/eligibility", null, 200);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (String key : List.of("c-1", "c-2")) {
            Callable<Integer> task = () -> {
                start.await();
                return mvc.perform(post("/api/orders/" + id + "/submit").header("Idempotency-Key", key))
                        .andReturn().getResponse().getStatus();
            };
            results.add(pool.submit(task));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> f : results) statuses.add(f.get());
        pool.shutdown();
        assertThat(statuses).containsExactlyInAnyOrder(202, 409);
        assertThat(outbox("ORD-" + id, "OrderSubmitted")).hasSize(1);
    }

    // ---------------------------------------------------------------- ACH

    @Test
    @DisplayName("ACH deposit: ELIGIBLE, queued as ACH_DEPOSIT with the bank's last 4 digits")
    void achDeposit() throws Exception {
        long id = ach(1, 1, "INCOMING", "250.00");
        assertThat(postJson("/api/orders/" + id + "/eligibility", null, 200).get("decision").asText()).isEqualTo("ELIGIBLE");
        JsonNode o = submit(id, "ach-1", 202).get("order");
        assertThat(o.get("orderType").asText()).isEqualTo("ACH_DEPOSIT");
        assertThat(o.get("toAccountId").asLong()).isEqualTo(1L);
        assertThat(o.get("bankLast4").asText()).isEqualTo("6701");
        assertThat(outbox("ORD-" + id, "OrderSubmitted").get(0).getBody()).contains("\"bankLast4\":\"6701\"");
    }

    @Test
    @DisplayName("ACH withdrawal rules: cooling-off, pending link, withdrawable cash, disabled direction")
    void achWithdrawalRules() throws Exception {
        assertThat(reasons(ach(3, 2, "OUTGOING", "100"))).containsExactly("BANK_COOLING_OFF");
        assertThat(reasons(ach(2, 5, "OUTGOING", "100"))).contains("BANK_RELATIONSHIP_NOT_APPROVED");
        JsonNode r = check(ach(7, 7, "OUTGOING", "2000"));
        assertThat(r.at("/reasons/0/code").asText()).isEqualTo("INSUFFICIENT_WITHDRAWABLE");
        assertThat(r.at("/reasons/0/message").asText()).contains("1200");
        assertThat(reasons(ach(9, 9, "OUTGOING", "100"))).containsExactly("ACH_DIRECTION_DISABLED");
        assertThat(reasons(ach(1, 2, "INCOMING", "100"))).containsExactly("BANK_RELATIONSHIP_NOT_FOUND");
    }

    @Test
    @DisplayName("ACH return: COMPLETED -> RETURNED, then withdrawals are blocked (RECENT_ACH_RETURN)")
    void achReturnBlocksWithdrawals() throws Exception {
        account(10, "BROKERAGE", "INDIVIDUAL", List.of(B), ALL);
        bank(10, 10, "APPROVED", true, Duration.ofDays(90));
        cash(10, "5000", "5000");
        long dep = ach(10, 10, "INCOMING", "300.01");
        check(dep);
        submit(dep, "ret-1", 202);
        transaction(dep, 900L, "SENT_TO_CLEARING", null);
        transaction(dep, 900L, "SETTLED", null);
        transaction(dep, 900L, "RETURNED", "R01");
        assertThat(order(dep).get("status").asText()).isEqualTo("RETURNED");
        assertThat(reasons(ach(10, 10, "OUTGOING", "50"))).containsExactly("RECENT_ACH_RETURN");
    }

    // ---------------------------------------------------------------- policies

    @Test
    @DisplayName("Policies: code default, seeded override, ACCOUNT override by ADMIN changes the decision")
    void policies() throws Exception {
        JsonNode catalog = getJson("/api/policies");
        assertThat(catalog.findValuesAsText("key")).contains("ach.withdrawal.approval-threshold", "cash.daily-limit");
        JsonNode effective = getJson("/api/policies/effective?accountId=1");
        assertThat(find(effective, "ach.deposit.daily-limit").get("source").asText()).isEqualTo("ACCOUNT=1");
        assertThat(find(effective, "cash.daily-limit").get("source").asText()).contains("BROKERAGE");

        assertThat(putJson("/api/policies/ach.withdrawal.approval-threshold",
                "{\"scope\":\"ACCOUNT\",\"scopeValue\":\"1\",\"value\":100,\"updatedBy\":\"fa-anna\"}", 403)
                .get("code").asText()).isEqualTo("HO_REQUIRED");
        putJson("/api/policies/ach.withdrawal.approval-threshold",
                "{\"scope\":\"ACCOUNT\",\"scopeValue\":\"1\",\"value\":100,\"updatedBy\":\"ho-helen\"}", 200);
        long id = ach(1, 1, "OUTGOING", "150");
        assertThat(check(id).get("approvalRequired").asBoolean()).isTrue();
        mvc.perform(delete("/api/policies/ach.withdrawal.approval-threshold?scope=ACCOUNT&scopeValue=1&deletedBy=ho-helen"))
                .andReturn();
        assertThat(check(ach(1, 1, "OUTGOING", "151")).get("approvalRequired").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("One order, several transactions: each checked on its own, submitted together, completed when all settle")
    void multiAssetJournal() throws Exception {
        when(portfolio.findAsset("EDU-ACME")).thenReturn(Optional.of(
                new Asset("EDU-ACME", "SECURITY", "Edu Acme", "USD", 0, "ACTIVE", new BigDecimal("125.50"), null)));
        when(portfolio.positions(anyLong())).thenAnswer(i -> List.of(
                new Position("USD", "CASH", new BigDecimal("50000"), BigDecimal.ONE, new BigDecimal("50000"), "USD"),
                new Position("EDU-ACME", "SECURITY", new BigDecimal("100"), new BigDecimal("125.50"),
                        new BigDecimal("12550"), "USD")));
        String body = """
                {"fromAccountId":1,"toAccountId":3,"createdBy":"fa-anna",
                 "legs":[{"assetCode":"edu-acme","quantity":5},{"assetCode":"USD","quantity":200}]}""";
        JsonNode created = postJson("/api/transfers", body, 201);
        long id = created.get("id").asLong();
        assertThat(created.get("orderType").asText()).isEqualTo("JOURNAL_SECURITIES");
        assertThat(created.get("legs")).extracting(n -> n.get("legRef").asText())
                .containsExactly("ORD-" + id + "-1", "ORD-" + id + "-2");
        assertThat(created.get("legs")).extracting(n -> n.get("orderType").asText())
                .containsExactly("JOURNAL_SECURITIES", "JOURNAL_CASH");

        assertThat(check(id).get("decision").asText()).isEqualTo("ELIGIBLE");
        assertThat(order(id).get("legs")).extracting(n -> n.get("decision").asText())
                .containsExactly("ELIGIBLE", "ELIGIBLE");
        submit(id, "multi-" + id, 202);
        String command = outbox("ORD-" + id, "OrderSubmitted").get(0).getBody();
        assertThat(command).contains("ORD-" + id + "-1").contains("ORD-" + id + "-2").contains("\"legs\"");

        legTransaction(id, "ORD-" + id + "-1", 901L, "PENDING");
        assertThat(order(id).get("status").asText()).isEqualTo("PROCESSING");
        legTransaction(id, "ORD-" + id + "-1", 901L, "SETTLED");
        legTransaction(id, "ORD-" + id + "-2", 902L, "PENDING");
        assertThat(order(id).get("status").asText()).isEqualTo("PROCESSING");
        legTransaction(id, "ORD-" + id + "-2", 902L, "SETTLED");
        JsonNode done = order(id);
        assertThat(done.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(done.get("legs")).extracting(n -> n.get("transactionStatus").asText())
                .containsExactly("SETTLED", "SETTLED");

        // one transaction refused by the rules makes the whole order INELIGIBLE; the other one stays ELIGIBLE
        long bad = postJson("/api/transfers", """
                {"fromAccountId":1,"toAccountId":3,"createdBy":"fa-anna",
                 "legs":[{"assetCode":"EDU-ACME","quantity":500},{"assetCode":"USD","quantity":100}]}""", 201)
                .get("id").asLong();
        JsonNode result = check(bad);
        assertThat(result.get("decision").asText()).isEqualTo("INELIGIBLE");
        assertThat(result.get("reasons").findValuesAsText("message")).allMatch(m -> m.startsWith("[EDU-ACME] "));
        assertThat(order(bad).get("legs")).extracting(n -> n.get("decision").asText())
                .containsExactly("INELIGIBLE", "ELIGIBLE");
        assertThat(postJson("/api/eligibility/check", """
                {"fromAccountId":1,"toAccountId":3,
                 "legs":[{"assetCode":"EDU-ACME","quantity":500},{"assetCode":"USD","quantity":100}]}""", 200)
                .get("decision").asText()).isEqualTo("INELIGIBLE");

        assertThat(postJson("/api/transfers", """
                {"fromAccountId":1,"toAccountId":3,
                 "legs":[{"assetCode":"USD","quantity":1},{"assetCode":"usd","quantity":2}]}""", 400)
                .get("code").asText()).isEqualTo("DUPLICATE_LEG_ASSET");
    }

    // ---------------------------------------------------------------- helpers

    long create(long from, long to, String qty, String by) throws Exception {
        String body = "{\"fromAccountId\":" + from + ",\"toAccountId\":" + to + ",\"assetCode\":\"USD\",\"quantity\":"
                + qty + ",\"createdBy\":\"" + by + "\"}";
        return postJson("/api/transfers", body, 201).get("id").asLong();
    }

    long ach(long account, long bank, String direction, String amount) throws Exception {
        String body = "{\"accountId\":" + account + ",\"bankRelationshipId\":" + bank + ",\"direction\":\"" + direction
                + "\",\"amount\":" + amount + ",\"createdBy\":\"fa-anna\"}";
        return postJson("/api/ach-transfers", body, 201).get("id").asLong();
    }

    long queued(long from, long to, String qty) throws Exception {
        long id = create(from, to, qty, "fa-anna");
        postJson("/api/orders/" + id + "/eligibility", null, 200);
        submit(id, "q-" + id, 202);
        return id;
    }

    JsonNode check(long id) throws Exception {
        return postJson("/api/orders/" + id + "/eligibility", null, 200);
    }

    List<String> reasons(long id) throws Exception {
        return check(id).get("reasons").findValuesAsText("code");
    }

    void transaction(long orderId, long txId, String status, String reasonCode) {
        tx.executeWithoutResult(s -> listener.handle(new TransactionStatusChanged(txId, orderId, "ORD-" + orderId,
                null, status, null, null, null, "USD", BigDecimal.ONE, reasonCode,
                reasonCode == null ? null : "simulated " + reasonCode, null, Instant.now())));
    }

    void legTransaction(long orderId, String legRef, long txId, String status) {
        tx.executeWithoutResult(s -> listener.handle(new TransactionStatusChanged(txId, orderId, legRef,
                null, status, null, 1L, 3L, null, BigDecimal.ONE, null, null, null, Instant.now())));
    }

    JsonNode order(long id) throws Exception {
        return getJson("/api/orders/" + id);
    }

    List<OutboxMessage> outbox(String ref, String type) {
        return outbox.findAll().stream().filter(m -> m.getType().equals(type))
                .filter(m -> m.getBody().contains("\"correlationId\":\"" + ref + "\"")).toList();
    }

    List<String> outboxTypes(String ref) {
        return outbox.findAll().stream().filter(m -> m.getBody().contains("\"correlationId\":\"" + ref + "\""))
                .sorted((a, b) -> Long.compare(a.getId(), b.getId())).map(OutboxMessage::getType).toList();
    }

    static JsonNode find(JsonNode array, String key) {
        for (JsonNode n : array) {
            if (n.get("key").asText().equals(key)) return n;
        }
        throw new AssertionError("no " + key);
    }

    JsonNode submit(long id, String key, int expected) throws Exception {
        MvcResult r = mvc.perform(post("/api/orders/" + id + "/submit").header("Idempotency-Key", key)).andReturn();
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(expected);
        return json.readTree(r.getResponse().getContentAsString());
    }

    JsonNode execute(long id, String key, int expected) throws Exception {
        MvcResult r = mvc.perform(post("/api/transfers/" + id + "/execute").header("Idempotency-Key", key)).andReturn();
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(expected);
        return json.readTree(r.getResponse().getContentAsString());
    }

    JsonNode postJson(String url, String body, int expected) throws Exception {
        var req = post(url);
        if (body != null) req = req.contentType(MediaType.APPLICATION_JSON).content(body);
        MvcResult r = mvc.perform(req).andReturn();
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(expected);
        return json.readTree(r.getResponse().getContentAsString());
    }

    JsonNode putJson(String url, String body, int expected) throws Exception {
        MvcResult r = mvc.perform(put(url).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
        assertThat(r.getResponse().getStatus()).as(r.getResponse().getContentAsString()).isEqualTo(expected);
        return json.readTree(r.getResponse().getContentAsString());
    }

    JsonNode getJson(String url) throws Exception {
        return json.readTree(mvc.perform(get(url)).andReturn().getResponse().getContentAsString());
    }
}
