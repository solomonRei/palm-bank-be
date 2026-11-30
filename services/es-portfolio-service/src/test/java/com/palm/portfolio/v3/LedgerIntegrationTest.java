package com.palm.portfolio.v3;

import com.fasterxml.jackson.databind.JsonNode;
import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.TransactionStatusChanged;
import com.palm.portfolio.ledger.AchClearingService;
import com.palm.portfolio.ledger.CashBalanceResponse;
import com.palm.portfolio.ledger.CashService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class LedgerIntegrationTest extends V3Support {

    @Autowired
    AchClearingService clearing;
    @Autowired
    CashService cash;

    private void clearAfterClearingWindow() {
        clearing.clearDue(Instant.now().plusSeconds(60));
    }

    private TransactionStatusChanged payload(EventEnvelope e) throws Exception {
        return json.treeToValue(e.payload(), TransactionStatusChanged.class);
    }

    @Test
    void securitiesJournalSettlesInOneStepAndPublishesPendingThenSettled() throws Exception {
        long from = newAccount();
        long to = newAccount();
        position(from, "EDU-ACME", "100");
        String ref = ref("ORD-JNLS");

        submit(ref, "JOURNAL_SECURITIES", from, to, "EDU-ACME", "40");

        assertThat(quantity(from, "EDU-ACME")).isEqualByComparingTo("60");
        assertThat(quantity(to, "EDU-ACME")).isEqualByComparingTo("40");
        assertThat(routingKeys(ref)).containsExactly("transaction.pending", "transaction.settled");
        TransactionStatusChanged settled = payload(published(ref).get(1));
        assertThat(settled.status()).isEqualTo("SETTLED");
        assertThat(settled.previousStatus()).isEqualTo("PENDING");
        assertThat(settled.orderType()).isEqualTo("JOURNAL_SECURITIES");
        assertThat(settled.fromAccountId()).isEqualTo(from);
        assertThat(published(ref).get(1).type()).isEqualTo(TransactionStatusChanged.TYPE);

        mvc.perform(get("/api/portfolio/transactions/by-order/{ref}", ref))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SETTLED"))
                .andExpect(jsonPath("$.settledAt").isNotEmpty());
        mvc.perform(get("/api/portfolio/settlements/{ref}", ref))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fromBalanceAfter").value(60));
    }

    @Test
    void redeliveredMessageAndRepeatedOrderAreAppliedOnce() throws Exception {
        long from = newAccount();
        long to = newAccount();
        position(from, "USD", "500");
        String ref = ref("ORD-JNLC");
        EventEnvelope envelope = submit(ref, "JOURNAL_CASH", from, to, "USD", "100");

        orders.on(envelope);                                                        // same messageId (inbox)
        submit(ref, "JOURNAL_CASH", from, to, "USD", "100");                        // new messageId, same orderRef

        assertThat(quantity(from, "USD")).isEqualByComparingTo("400");
        assertThat(quantity(to, "USD")).isEqualByComparingTo("100");
        assertThat(routingKeys(ref)).hasSize(2);
    }

    @Test
    void insufficientFundsAndHaltedAssetAreRejectedNotThrown() throws Exception {
        long from = newAccount();
        long to = newAccount();
        position(from, "EDU-ACME", "5");
        position(from, "EDU-HALT", "5");

        String poor = ref("ORD-POOR");
        submit(poor, "JOURNAL_SECURITIES", from, to, "EDU-ACME", "6");
        assertThat(routingKeys(poor)).containsExactly("transaction.pending", "transaction.rejected");
        assertThat(payload(published(poor).get(1)).reasonCode()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(quantity(from, "EDU-ACME")).isEqualByComparingTo("5");

        String halted = ref("ORD-HALT");
        submit(halted, "JOURNAL_SECURITIES", from, to, "EDU-HALT", "1");
        mvc.perform(get("/api/portfolio/transactions/by-order/{ref}", halted))
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.reasonCode").value("ASSET_NOT_TRANSFERABLE"));
        mvc.perform(get("/api/portfolio/transactions").param("accountId", String.valueOf(from))
                        .param("status", "REJECTED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void achDepositClearsThenStaysOnHoldUntilReleased() throws Exception {
        long account = newAccount();
        position(account, "USD", "200");
        String ref = ref("ORD-DEP");

        submit(ref, "ACH_DEPOSIT", null, account, "USD", "1000.00");
        assertThat(routingKeys(ref)).containsExactly("transaction.pending", "transaction.sent_to_clearing");
        assertThat(payload(published(ref).get(1)).expectedSettlementAt()).isAfter(Instant.now());
        mvc.perform(get("/api/portfolio/accounts/{id}/cash", account))
                .andExpect(jsonPath("$[0].currency").value("USD"))
                .andExpect(jsonPath("$[0].cash").value(200))
                .andExpect(jsonPath("$[0].pendingIncoming").value(1000));

        clearAfterClearingWindow();

        assertThat(routingKeys(ref)).containsExactly("transaction.pending", "transaction.sent_to_clearing",
                "transaction.settled");
        JsonNode usd = json.readTree(mvc.perform(get("/api/portfolio/accounts/{id}/cash", account))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get(0);
        assertThat(usd.get("cash").decimalValue()).isEqualByComparingTo("1200");
        assertThat(usd.get("withdrawable").decimalValue()).isEqualByComparingTo("200");
        assertThat(usd.get("pendingIncoming").decimalValue()).isEqualByComparingTo("0");
        assertThat(usd.get("holds")).hasSize(1);
        assertThat(usd.get("holds").get(0).get("amount").decimalValue()).isEqualByComparingTo("1000");
        assertThat(usd.get("holds").get(0).has("transactionId")).isTrue();
        assertThat(usd.get("holds").get(0).has("releaseAt")).isTrue();

        // after the hold period everything is withdrawable
        CashBalanceResponse later = cash.balances(account, Instant.now().plusSeconds(3600)).get(0);
        assertThat(later.withdrawable()).isEqualByComparingTo("1200");
        assertThat(later.holds()).isEmpty();
    }

    @Test
    void withdrawalOfHeldMoneyIsRejectedAsInsufficientWithdrawable() throws Exception {
        long account = newAccount();
        position(account, "USD", "100");
        submit(ref("ORD-DEP"), "ACH_DEPOSIT", null, account, "USD", "500");
        clearAfterClearingWindow();                                    // cash 600, 500 on hold

        String ref = ref("ORD-WD");
        submit(ref, "ACH_WITHDRAWAL", account, null, "USD", "300");

        assertThat(routingKeys(ref)).containsExactly("transaction.pending", "transaction.rejected");
        assertThat(payload(published(ref).get(1)).reasonCode()).isEqualTo("INSUFFICIENT_WITHDRAWABLE");
        assertThat(quantity(account, "USD")).isEqualByComparingTo("600");
    }

    @Test
    void returnedWithdrawalGivesTheReservedMoneyBack() throws Exception {
        long account = newAccount();
        position(account, "USD", "1000");
        String ref = ref("ORD-R01");

        submit(ref, "ACH_WITHDRAWAL", account, null, "USD", "250.01");    // .01 → R01 Insufficient Funds
        assertThat(quantity(account, "USD")).isEqualByComparingTo("749.99");  // reserved at once
        mvc.perform(get("/api/portfolio/accounts/{id}/cash", account))
                .andExpect(jsonPath("$[0].pendingOutgoing").value(250.01))
                .andExpect(jsonPath("$[0].withdrawable").value(749.99));

        clearAfterClearingWindow();

        assertThat(quantity(account, "USD")).isEqualByComparingTo("1000");
        assertThat(routingKeys(ref)).last().isEqualTo("transaction.returned");
        TransactionStatusChanged returned = payload(published(ref).get(2));
        assertThat(returned.reasonCode()).isEqualTo("R01");
        assertThat(returned.reason()).isEqualTo("Insufficient Funds");
        assertThat(returned.previousStatus()).isEqualTo("SENT_TO_CLEARING");
    }

    @Test
    void clearedWithdrawalSettlesAndReturnedDepositNeverCredits() throws Exception {
        long account = newAccount();
        position(account, "USD", "1000");
        String withdrawal = ref("ORD-WD");
        String deposit = ref("ORD-R03");
        submit(withdrawal, "ACH_WITHDRAWAL", account, null, "USD", "400");
        submit(deposit, "ACH_DEPOSIT", null, account, "USD", "70.03");      // .03 → R03

        assertThat(clearing.clearDue(Instant.now().minusSeconds(3600))).isZero(); // nothing due yet
        clearAfterClearingWindow();

        assertThat(routingKeys(withdrawal)).last().isEqualTo("transaction.settled");
        assertThat(routingKeys(deposit)).last().isEqualTo("transaction.returned");
        assertThat(quantity(account, "USD")).isEqualByComparingTo("600");
        mvc.perform(get("/api/portfolio/transactions/by-order/{ref}", deposit))
                .andExpect(jsonPath("$.status").value("RETURNED"))
                .andExpect(jsonPath("$.reasonCode").value("R03"));
        mvc.perform(get("/api/portfolio/transactions/{id}", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TRANSACTION_NOT_FOUND"));
    }
}
