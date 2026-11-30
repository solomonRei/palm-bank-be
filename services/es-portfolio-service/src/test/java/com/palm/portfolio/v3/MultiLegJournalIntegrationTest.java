package com.palm.portfolio.v3;

import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.OrderSubmitted;
import com.palm.messaging.contract.Contracts.TransactionStatusChanged;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** One order, several transactions (one per asset): all settle together or none does. */
@SpringBootTest
@AutoConfigureMockMvc
class MultiLegJournalIntegrationTest extends V3Support {

    private EventEnvelope submitLegs(String orderRef, long from, long to, OrderSubmitted.Leg... legs) {
        OrderSubmitted order = new OrderSubmitted(77L, orderRef, "JOURNAL_SECURITIES", from, to, legs[0].assetCode(),
                legs[0].quantity(), null, null, null, Instant.now(), List.of(legs));
        EventEnvelope envelope = EventEnvelope.of(OrderSubmitted.TYPE, "test", orderRef, Instant.now(),
                json.valueToTree(order));
        orders.on(envelope);
        return envelope;
    }

    private static OrderSubmitted.Leg leg(String ref, String type, String asset, String quantity) {
        return new OrderSubmitted.Leg(ref, type, asset, new BigDecimal(quantity));
    }

    @Test
    void allTransactionsOfTheOrderSettleTogether() throws Exception {
        long from = newAccount();
        long to = newAccount();
        position(from, "EDU-ACME", "10");
        position(from, "USD", "500");
        String ref = ref("ORD-MULTI");

        EventEnvelope envelope = submitLegs(ref, from, to,
                leg(ref + "-1", "JOURNAL_SECURITIES", "EDU-ACME", "4"),
                leg(ref + "-2", "JOURNAL_CASH", "USD", "120"));

        assertThat(quantity(from, "EDU-ACME")).isEqualByComparingTo("6");
        assertThat(quantity(to, "EDU-ACME")).isEqualByComparingTo("4");
        assertThat(quantity(from, "USD")).isEqualByComparingTo("380");
        assertThat(quantity(to, "USD")).isEqualByComparingTo("120");
        assertThat(routingKeys(ref + "-1")).containsExactly("transaction.pending", "transaction.settled");
        assertThat(routingKeys(ref + "-2")).containsExactly("transaction.pending", "transaction.settled");
        TransactionStatusChanged cash = json.treeToValue(published(ref + "-2").get(1).payload(),
                TransactionStatusChanged.class);
        assertThat(cash.orderId()).isEqualTo(77L);
        assertThat(cash.orderType()).isEqualTo("JOURNAL_CASH");
        mvc.perform(get("/api/portfolio/transactions/by-order/{ref}", ref + "-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SETTLED"));

        // redelivery and a repeated command do nothing
        orders.on(envelope);
        submitLegs(ref, from, to, leg(ref + "-1", "JOURNAL_SECURITIES", "EDU-ACME", "4"),
                leg(ref + "-2", "JOURNAL_CASH", "USD", "120"));
        assertThat(quantity(from, "USD")).isEqualByComparingTo("380");
        assertThat(routingKeys(ref + "-2")).hasSize(2);
    }

    @Test
    void oneRefusedTransactionRejectsTheWholeOrder() throws Exception {
        long from = newAccount();
        long to = newAccount();
        position(from, "EDU-ACME", "10");
        position(from, "USD", "50");
        String ref = ref("ORD-MULTI");

        submitLegs(ref, from, to,
                leg(ref + "-1", "JOURNAL_SECURITIES", "EDU-ACME", "4"),
                leg(ref + "-2", "JOURNAL_CASH", "USD", "120"));     // only 50 USD

        assertThat(quantity(from, "EDU-ACME")).isEqualByComparingTo("10");
        assertThat(quantity(to, "EDU-ACME")).isEqualByComparingTo("0");
        assertThat(quantity(from, "USD")).isEqualByComparingTo("50");
        assertThat(routingKeys(ref + "-1")).containsExactly("transaction.pending", "transaction.rejected");
        assertThat(routingKeys(ref + "-2")).containsExactly("transaction.pending", "transaction.rejected");
        TransactionStatusChanged shares = json.treeToValue(published(ref + "-1").get(1).payload(),
                TransactionStatusChanged.class);
        assertThat(shares.reasonCode()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(shares.reason()).contains(ref + "-2").contains("USD");
        TransactionStatusChanged cash = json.treeToValue(published(ref + "-2").get(1).payload(),
                TransactionStatusChanged.class);
        assertThat(cash.reason()).startsWith("Account " + from + " holds 50");
    }

    @Test
    void aSuspendedAssetStopsTheOrderBeforeAnythingMoves() throws Exception {
        long from = newAccount();
        long to = newAccount();
        position(from, "USD", "500");
        position(from, "EDU-HALT", "5");
        String ref = ref("ORD-MULTI");

        submitLegs(ref, from, to,
                leg(ref + "-1", "JOURNAL_CASH", "USD", "100"),
                leg(ref + "-2", "JOURNAL_SECURITIES", "EDU-HALT", "1"));

        assertThat(quantity(from, "USD")).isEqualByComparingTo("500");
        assertThat(routingKeys(ref + "-1")).containsExactly("transaction.pending", "transaction.rejected");
        TransactionStatusChanged halted = json.treeToValue(published(ref + "-2").get(1).payload(),
                TransactionStatusChanged.class);
        assertThat(halted.reasonCode()).isEqualTo("ASSET_NOT_TRANSFERABLE");
    }
}
