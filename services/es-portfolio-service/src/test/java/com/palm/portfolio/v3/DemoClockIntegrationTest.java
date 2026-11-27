package com.palm.portfolio.v3;

import com.palm.messaging.EventEnvelope;
import com.palm.messaging.contract.Contracts.OrderSubmitted;
import com.palm.messaging.contract.Contracts.TransactionStatusChanged;
import com.palm.portfolio.ledger.DemoClockService;
import com.palm.portfolio.ledger.DemoClockService.Preset;
import com.palm.portfolio.ledger.JournalSettlementService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/** Orders received on a (simulated) weekend wait for the next business window, then settle. */
@SpringBootTest(properties = {"palm.business-hours.enabled=true", "palm.journal.settlement-seconds=5"})
@AutoConfigureMockMvc
class DemoClockIntegrationTest extends V3Support {

    @Autowired
    DemoClockService demoClock;
    @Autowired
    JournalSettlementService settlement;

    @AfterEach
    void realTime() {
        demoClock.reset();
    }

    @Test
    void weekendOrderWaitsForMondayOpen() throws Exception {
        DemoClockService.State saturday = demoClock.apply(Preset.WEEKEND);
        assertThat(saturday.simulated()).isTrue();
        assertThat(saturday.now().atZone(ZoneId.of("America/New_York")).getDayOfWeek()).isEqualTo(DayOfWeek.SATURDAY);
        mvc.perform(get("/api/portfolio/business-window")).andExpect(jsonPath("$.open").value(false));

        long from = newAccount();
        long to = newAccount();
        position(from, "USD", "300");
        String ref = ref("ORD-WKND");
        OrderSubmitted order = new OrderSubmitted(79L, ref, "JOURNAL_CASH", from, to, "USD", new BigDecimal("100"),
                null, null, null, Instant.now());
        orders.on(EventEnvelope.of(OrderSubmitted.TYPE, "test", ref, Instant.now(), json.valueToTree(order)));

        TransactionStatusChanged pending = json.treeToValue(published(ref).get(0).payload(),
                TransactionStatusChanged.class);
        assertThat(pending.reasonCode()).isEqualTo("AWAITING_BUSINESS_HOURS");
        assertThat(pending.expectedSettlementAt().atZone(ZoneId.of("America/New_York")).getDayOfWeek())
                .isEqualTo(DayOfWeek.MONDAY);
        settlement.settleDueNow();
        assertThat(quantity(to, "USD")).isEqualByComparingTo("0");     // still the weekend

        demoClock.apply(Preset.NEXT_OPEN);                               // Monday 09:30:01
        settlement.settleDueNow();
        assertThat(quantity(to, "USD")).isEqualByComparingTo("0");     // 5 s of processing not over yet

        demoClock.setLocal(pending.expectedSettlementAt().atZone(ZoneId.of("America/New_York")).toLocalDateTime()
                .plusSeconds(2), null);
        settlement.settleDueNow();
        assertThat(quantity(to, "USD")).isEqualByComparingTo("100");
        assertThat(routingKeys(ref)).containsExactly("transaction.pending", "transaction.settled");
    }
}
