package com.palm.alert;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.alert.directory.NotificationDirectory;
import com.palm.alert.directory.NotificationDirectory.DirectoryUnavailableException;
import com.palm.alert.directory.NotificationDirectory.Recipient;
import com.palm.alert.model.AlertStatus;
import com.palm.alert.model.AlertType;
import com.palm.alert.model.Channel;
import com.palm.alert.model.DeliveryStatus;
import com.palm.alert.model.Severity;
import com.palm.alert.persistence.AlertDeliveryEntity;
import com.palm.alert.persistence.AlertDeliveryRepository;
import com.palm.alert.persistence.AlertEntity;
import com.palm.alert.persistence.AlertRepository;
import com.palm.alert.persistence.TrackedOrderRepository;
import com.palm.alert.service.AlertEventListener;
import com.palm.alert.service.DestinationMasker;
import com.palm.alert.service.OrderSlaTracker;
import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.AccountConfigurationChanged;
import com.palm.messaging.contract.Contracts.BankRelationshipChanged;
import com.palm.messaging.contract.Contracts.OrderStatusChanged;
import com.palm.messaging.contract.Contracts.ProfileChanged;
import com.palm.messaging.contract.Contracts.RebalanceEvaluated;
import com.palm.messaging.contract.Contracts.TransactionStatusChanged;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AlertServiceTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired AlertEventListener listener;
    @Autowired OrderSlaTracker sla;
    @Autowired AlertRepository alerts;
    @Autowired AlertDeliveryRepository deliveries;
    @Autowired TrackedOrderRepository tracked;
    @Autowired JdbcTemplate jdbc;
    @MockBean NotificationDirectory directory;

    @BeforeEach
    void setUp() {
        deliveries.deleteAll();
        alerts.deleteAll();
        tracked.deleteAll();
        jdbc.update("delete from inbox_message");
        // Account N is owned by party N*10, who wants EMAIL + SMS and mutes nothing.
        when(directory.accountRecipients(anyLong())).thenAnswer(inv -> {
            long account = inv.getArgument(0);
            return List.of(recipient(account * 10, Set.of()));
        });
        when(directory.party(anyLong())).thenAnswer(inv -> Optional.of(recipient(inv.getArgument(0), Set.of())));
    }

    // ---------- rules ----------

    @Test
    void settledJournalNotifiesSenderAndReceiverWithMaskedDestinations() {
        listener.on(tx("ORD-1", "JOURNAL_CASH", "SETTLED", 1L, 2L, "1500.00"));

        AlertEntity sent = only(AlertType.TRANSFER_SENT);
        AlertEntity received = only(AlertType.TRANSFER_RECEIVED);
        assertThat(sent.getAccountId()).isEqualTo(1L);
        assertThat(received.getAccountId()).isEqualTo(2L);
        assertThat(received.getMessage()).contains("Received 1500 USD from account 1");
        assertThat(received.getSeverity()).isEqualTo(Severity.INFO);

        List<AlertDeliveryEntity> d = deliveries.findByAlertIdOrderByIdAsc(received.getId());
        assertThat(d).extracting(AlertDeliveryEntity::getStatus).containsOnly(DeliveryStatus.SENT);
        assertThat(d).extracting(AlertDeliveryEntity::getDestination).contains("p***@example.test", "***0020");
    }

    @Test
    void redeliveredMessageIsIgnoredByInbox() {
        EventEnvelope e = tx("ORD-2", "JOURNAL_CASH", "SETTLED", 1L, 2L, "10");
        listener.on(e);
        listener.on(e);
        assertThat(alerts.count()).isEqualTo(2);
    }

    @Test
    void sameFactInNewMessageIsDeduplicatedByKey() {
        listener.on(tx("ORD-3", "JOURNAL_CASH", "SETTLED", 1L, 2L, "10"));
        listener.on(tx("ORD-3", "JOURNAL_CASH", "SETTLED", 1L, 2L, "10")); // new messageId, same business fact
        assertThat(alerts.count()).isEqualTo(2);
    }

    @Test
    void achDepositSettledAndReturned() {
        listener.on(tx("ORD-4", "ACH_DEPOSIT", "SETTLED", null, 5L, "200"));
        assertThat(only(AlertType.TRANSFER_RECEIVED).getAccountId()).isEqualTo(5L);

        EventEnvelope ret = envelope(TransactionStatusChanged.TYPE, new TransactionStatusChanged(41L, 4L, "ORD-4",
                "ACH_DEPOSIT", "RETURNED", "SETTLED", null, 5L, "USD", new BigDecimal("200"), "R01",
                "Insufficient funds", null, T0));
        listener.on(ret);
        AlertEntity a = only(AlertType.ACH_RETURNED);
        assertThat(a.getSeverity()).isEqualTo(Severity.CRITICAL);
        assertThat(a.getAccountId()).isEqualTo(5L);
        assertThat(a.getMessage()).contains("R01 Insufficient funds");
    }

    @Test
    void rejectedOrderWarnsSender() {
        listener.on(order("ORD-5", "JOURNAL_SECURITIES", "REJECTED", 1L, 2L, "5", T0, "INSUFFICIENT_POSITION"));
        AlertEntity a = only(AlertType.TRANSFER_REJECTED);
        assertThat(a.getAccountId()).isEqualTo(1L);
        assertThat(a.getSeverity()).isEqualTo(Severity.WARNING);
        assertThat(a.getMessage()).contains("INSUFFICIENT_POSITION");
    }

    @Test
    void largeWithdrawalOnlyAboveThreshold() {
        listener.on(order("ORD-6", "ACH_WITHDRAWAL", "QUEUED", 1L, null, "500", T0, null));
        assertThat(alerts.count()).isZero();
        listener.on(order("ORD-7", "ACH_WITHDRAWAL", "QUEUED", 1L, null, "15000", T0, null));
        assertThat(only(AlertType.LARGE_WITHDRAWAL).getAccountId()).isEqualTo(1L);
    }

    @Test
    void bankRelationshipApprovedAndRejected() {
        listener.on(envelope(BankRelationshipChanged.TYPE,
                new BankRelationshipChanged(9L, 3L, "APPROVED", "PENDING", "Chase", "6789", "Main", T0)));
        listener.on(envelope(BankRelationshipChanged.TYPE,
                new BankRelationshipChanged(10L, 3L, "REJECTED", "PENDING", "Wells", "1111", null, T0)));
        assertThat(only(AlertType.NEW_BANK_LINKED).getMessage()).contains("Chase ****6789");
        assertThat(only(AlertType.BANK_LINK_REJECTED).getAccountId()).isEqualTo(3L);
    }

    @Test
    void accountSettingsAndRebalanceRules() {
        listener.on(envelope(AccountConfigurationChanged.TYPE,
                new AccountConfigurationChanged(4L, List.of("dailyLimit"), "admin", T0)));
        assertThat(only(AlertType.ACCOUNT_SETTINGS_CHANGED).getMessage()).contains("admin").contains("dailyLimit");

        RebalanceEvaluated.Drift drift = new RebalanceEvaluated.Drift("AAPL", new BigDecimal("40"),
                new BigDecimal("52.5"), new BigDecimal("12.5"), true);
        listener.on(envelope(RebalanceEvaluated.TYPE, new RebalanceEvaluated(4L, 1L, "Growth", false,
                new BigDecimal("1"), List.of(), List.of(), "ORD-8", T0)));
        assertThat(alerts.findAll()).noneMatch(a -> a.getType() == AlertType.REBALANCE_REQUIRED);
        listener.on(envelope(RebalanceEvaluated.TYPE, new RebalanceEvaluated(4L, 1L, "Growth", true,
                new BigDecimal("12.5"), List.of(drift), List.of(), "ORD-9", T0)));
        assertThat(only(AlertType.REBALANCE_REQUIRED).getMessage()).contains("AAPL 52.5% vs target 40%");
    }

    @Test
    void unknownEventTypeIsIgnored() {
        listener.on(EventEnvelope.of("SomethingNew", "test", "c", T0, mapper.createObjectNode().put("x", 1)));
        assertThat(alerts.count()).isZero();
    }

    // ---------- delivery ----------

    @Test
    void mutedTypeIsSkippedButSecurityAlertIgnoresMute() {
        Set<String> muted = Set.of("TRANSFER_RECEIVED", "CONTACT_DETAILS_CHANGED");
        when(directory.accountRecipients(2L)).thenReturn(List.of(recipient(20L, muted)));
        when(directory.party(20L)).thenReturn(Optional.of(recipient(20L, muted)));

        listener.on(tx("ORD-10", "JOURNAL_CASH", "SETTLED", 1L, 2L, "10"));
        assertThat(deliveries.findByAlertIdOrderByIdAsc(only(AlertType.TRANSFER_RECEIVED).getId()))
                .extracting(AlertDeliveryEntity::getStatus).containsOnly(DeliveryStatus.SKIPPED);

        listener.on(envelope(ProfileChanged.TYPE, new ProfileChanged(20L, List.of("email"), T0)));
        AlertEntity security = only(AlertType.CONTACT_DETAILS_CHANGED);
        assertThat(security.getPartyId()).isEqualTo(20L);
        assertThat(deliveries.findByAlertIdOrderByIdAsc(security.getId()))
                .extracting(AlertDeliveryEntity::getStatus).containsOnly(DeliveryStatus.SENT);
    }

    @Test
    void iamDownStillStoresAlertWithFailedDelivery() {
        when(directory.accountRecipients(anyLong())).thenThrow(new DirectoryUnavailableException("IAM unavailable", null));
        listener.on(tx("ORD-11", "ACH_WITHDRAWAL", "SETTLED", 1L, null, "50"));
        AlertEntity a = only(AlertType.TRANSFER_SENT);
        List<AlertDeliveryEntity> d = deliveries.findByAlertIdOrderByIdAsc(a.getId());
        assertThat(d).hasSize(1);
        assertThat(d.get(0).getStatus()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(d.get(0).getChannel()).isEqualTo(Channel.UNKNOWN);
        assertThat(d.get(0).getReason()).contains("IAM unavailable");
    }

    @Test
    void masking() {
        assertThat(DestinationMasker.email("chris@example.test")).isEqualTo("c***@example.test");
        assertThat(DestinationMasker.phone("+1 (555) 010-1234")).isEqualTo("***1234");
        assertThat(DestinationMasker.email(null)).isNull();
    }

    // ---------- SLA ----------

    @Test
    void journalDelayedAlertRaisedAfterSlaAndResolvedOnCompletion() {
        listener.on(order("ORD-12", "JOURNAL_CASH", "QUEUED", 1L, 2L, "100", T0, null));
        assertThat(sla.checkSla(T0.plusSeconds(20))).isZero();
        assertThat(sla.checkSla(T0.plusSeconds(31))).isEqualTo(2);
        assertThat(sla.checkSla(T0.plusSeconds(60))).isZero(); // alerted once
        assertThat(alerts.findAll()).filteredOn(a -> a.getType() == AlertType.TRANSFER_DELAYED)
                .extracting(AlertEntity::getAccountId).containsExactlyInAnyOrder(1L, 2L);

        listener.on(order("ORD-12", "JOURNAL_CASH", "COMPLETED", 1L, 2L, "100", T0.plusSeconds(70), null));
        listener.on(tx("ORD-12", "JOURNAL_CASH", "SETTLED", 1L, 2L, "100"));
        assertThat(alerts.findAll()).filteredOn(a -> a.getType() == AlertType.TRANSFER_DELAYED)
                .allSatisfy(a -> {
                    assertThat(a.getStatus()).isEqualTo(AlertStatus.RESOLVED);
                    assertThat(a.getResolvedAt()).isNotNull();
                });
        assertThat(only(AlertType.TRANSFER_RECEIVED).getAccountId()).isEqualTo(2L);
    }

    @Test
    void achUsesLongerSlaAndCompletedOrdersAreNotChecked() {
        listener.on(order("ORD-13", "ACH_DEPOSIT", "QUEUED", null, 5L, "100", T0, null));
        listener.on(order("ORD-14", "JOURNAL_CASH", "QUEUED", 1L, 2L, "1", T0, null));
        listener.on(order("ORD-14", "JOURNAL_CASH", "COMPLETED", 1L, 2L, "1", T0.plusSeconds(5), null));
        assertThat(sla.checkSla(T0.plusSeconds(60))).isZero();
        assertThat(sla.checkSla(T0.plusSeconds(91))).isEqualTo(1);
        assertThat(only(AlertType.TRANSFER_DELAYED).getAccountId()).isEqualTo(5L);
    }

    // ---------- API ----------

    @Test
    void listFiltersNewestFirstAndDetailHasDeliveries() throws Exception {
        listener.on(tx("ORD-15", "JOURNAL_CASH", "SETTLED", 1L, 2L, "10"));
        listener.on(order("ORD-16", "JOURNAL_CASH", "REJECTED", 1L, 2L, "10", T0, "LIMIT"));

        mvc.perform(get("/api/alerts").param("accountId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].type").value("TRANSFER_REJECTED"))
                .andExpect(jsonPath("$[1].type").value("TRANSFER_SENT"));
        mvc.perform(get("/api/alerts").param("severity", "WARNING").param("status", "OPEN"))
                .andExpect(jsonPath("$", hasSize(1)));

        Long id = only(AlertType.TRANSFER_RECEIVED).getId();
        mvc.perform(get("/api/alerts/{id}", id))
                .andExpect(jsonPath("$.accountId").value(2))
                .andExpect(jsonPath("$.deliveries", hasSize(2)))
                .andExpect(jsonPath("$.deliveries[0].status").value("SENT"));
    }

    @Test
    void acknowledgeFlowAndErrors() throws Exception {
        listener.on(tx("ORD-17", "JOURNAL_CASH", "SETTLED", 1L, 2L, "10"));
        Long id = only(AlertType.TRANSFER_SENT).getId();

        mvc.perform(post("/api/alerts/{id}/acknowledge", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"acknowledgedBy\":\"ops@palm\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACKNOWLEDGED"))
                .andExpect(jsonPath("$.acknowledgedBy").value("ops@palm"));
        mvc.perform(post("/api/alerts/{id}/acknowledge", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"acknowledgedBy\":\"ops@palm\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALERT_NOT_OPEN"));
        mvc.perform(post("/api/alerts/{id}/acknowledge", id).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(get("/api/alerts/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ALERT_NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/api/alerts/999999"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void summaryAndRootRedirect() throws Exception {
        listener.on(tx("ORD-18", "JOURNAL_CASH", "SETTLED", 1L, 2L, "10"));
        listener.on(order("ORD-19", "ACH_WITHDRAWAL", "QUEUED", 1L, null, "20000", T0, null));
        mvc.perform(get("/api/alerts/summary"))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.open").value(3))
                .andExpect(jsonPath("$.byType.LARGE_WITHDRAWAL").value(1))
                .andExpect(jsonPath("$.bySeverity.INFO").value(2))
                .andExpect(jsonPath("$.byStatus.OPEN").value(3));
        mvc.perform(get("/")).andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "/swagger-ui.html"));
    }

    // ---------- helpers ----------

    private AlertEntity only(AlertType type) {
        List<AlertEntity> found = alerts.findAll().stream().filter(a -> a.getType() == type).toList();
        assertThat(found).as("alerts of type %s", type).hasSize(1);
        return found.get(0);
    }

    private static Recipient recipient(long partyId, Set<String> muted) {
        return new Recipient(partyId, "party" + partyId + "@example.test", "+1 555 000 " + String.format("%04d", partyId),
                Set.of("EMAIL", "SMS"), muted);
    }

    private EventEnvelope tx(String ref, String orderType, String status, Long from, Long to, String qty) {
        return envelope(TransactionStatusChanged.TYPE, new TransactionStatusChanged(1L, 1L, ref, orderType, status,
                "SENT_TO_CLEARING", from, to, "USD", new BigDecimal(qty), null, null, null, T0));
    }

    private EventEnvelope order(String ref, String orderType, String status, Long from, Long to, String qty,
                                Instant at, String reasonCode) {
        return envelope(OrderStatusChanged.TYPE, new OrderStatusChanged(1L, ref, orderType, status, null, from, to,
                "USD", new BigDecimal(qty), "alice", reasonCode, reasonCode == null ? null : "rule failed", at));
    }

    private EventEnvelope envelope(String type, Object payload) {
        return EventEnvelope.of(type, "test", "corr", T0, mapper.valueToTree(payload));
    }
}
