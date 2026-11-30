package com.palm.portfolio.v3;

import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.OrderSubmitted;
import com.palm.portfolio.ledger.JournalSettlementService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** A journal takes a few seconds: it waits PENDING and the settlement job moves it later, all legs at once. */
@SpringBootTest(properties = "palm.journal.settlement-seconds=5")
@AutoConfigureMockMvc
class DelayedJournalIntegrationTest extends V3Support {

    @Autowired
    JournalSettlementService settlement;

    @Test
    void journalSettlesWhenItsProcessingTimeHasPassed() throws Exception {
        long from = newAccount();
        long to = newAccount();
        position(from, "EDU-ACME", "10");
        position(from, "USD", "500");
        String ref = ref("ORD-SLOW");
        OrderSubmitted order = new OrderSubmitted(78L, ref, "JOURNAL_SECURITIES", from, to, "EDU-ACME",
                new BigDecimal("4"), null, null, null, Instant.now(), List.of(
                new OrderSubmitted.Leg(ref + "-1", "JOURNAL_SECURITIES", "EDU-ACME", new BigDecimal("4")),
                new OrderSubmitted.Leg(ref + "-2", "JOURNAL_CASH", "USD", new BigDecimal("120"))));
        orders.on(EventEnvelope.of(OrderSubmitted.TYPE, "test", ref, Instant.now(), json.valueToTree(order)));

        assertThat(quantity(from, "EDU-ACME")).isEqualByComparingTo("10");
        assertThat(routingKeys(ref + "-1")).containsExactly("transaction.pending");

        settlement.settleDue(Instant.now());                   // not yet
        assertThat(quantity(to, "USD")).isEqualByComparingTo("0");

        settlement.settleDue(Instant.now().plusSeconds(10));
        assertThat(quantity(from, "EDU-ACME")).isEqualByComparingTo("6");
        assertThat(quantity(to, "USD")).isEqualByComparingTo("120");
        assertThat(routingKeys(ref + "-1")).containsExactly("transaction.pending", "transaction.settled");
        assertThat(routingKeys(ref + "-2")).containsExactly("transaction.pending", "transaction.settled");

        settlement.settleDue(Instant.now().plusSeconds(20)); // nothing left
        assertThat(routingKeys(ref + "-2")).hasSize(2);
    }
}
