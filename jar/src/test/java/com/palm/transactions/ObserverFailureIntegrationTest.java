package com.palm.transactions;

import com.palm.domain.event.TransferEvent;
import com.palm.domain.event.TransferEventListener;
import com.palm.domain.event.TransferEventType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** Observer failure handling: critical subscriber failure rolls everything back, non-critical is isolated. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ObserverFailureIntegrationTest.FailingListeners.class)
class ObserverFailureIntegrationTest extends ApiTestSupport {

    @Autowired
    private Switchable critical;

    @Autowired
    private Switchable nonCritical;

    @AfterEach
    void reset() {
        critical.fail = false;
        nonCritical.fail = false;
    }

    @Test
    void criticalListenerFailureRollsBackExecutionAndAudit() throws Exception {
        long from = createAccount("CURRENT", "USD");
        long to = createAccount("CURRENT", "USD");
        setPosition(from, "USD", "100");
        long id = createTransfer(from, to, "USD", "10");
        check(id);
        int auditBefore = call(get("/api/audit-events?transferId=" + id)).body().size();
        long executedBefore = call(get("/api/metrics/transfer-statistics")).body().get("executed").asLong();

        critical.fail = true;
        assertThat(execute(id, null).status()).isEqualTo(500);
        critical.fail = false;

        assertThat(call(get("/api/transfers/" + id)).text("status")).isEqualTo("ELIGIBLE");
        assertThat(balance(from, "USD")).isEqualByComparingTo("100");
        assertThat(balance(to, "USD")).isEqualByComparingTo("0");
        assertThat(call(get("/api/audit-events?transferId=" + id)).body().size()).isEqualTo(auditBefore);
        // statistics are counted after commit only: the rolled-back execution is not counted
        assertThat(call(get("/api/metrics/transfer-statistics")).body().get("executed").asLong()).isEqualTo(executedBefore);

        assertThat(execute(id, null).status()).isEqualTo(200); // works once the subscriber recovers
    }

    @Test
    void nonCriticalListenerFailureDoesNotBreakTheOperation() throws Exception {
        long from = createAccount("CURRENT", "USD");
        long to = createAccount("CURRENT", "USD");
        setPosition(from, "USD", "100");
        long id = createTransfer(from, to, "USD", "10");
        nonCritical.fail = true;

        assertThat(check(id).text("decision")).isEqualTo("ELIGIBLE");
        assertThat(execute(id, null).status()).isEqualTo(200);
        assertThat(call(get("/api/audit-events?transferId=" + id)).body().size()).isEqualTo(3);
    }

    static class Switchable implements TransferEventListener {
        private final String name;
        private final boolean isCritical;
        volatile boolean fail;

        Switchable(String name, boolean isCritical) {
            this.name = name;
            this.isCritical = isCritical;
        }

        @Override
        public void onEvent(TransferEvent event) {
            if (fail && event.type() != TransferEventType.TRANSFER_CREATED) {
                throw new IllegalStateException(name + " is down");
            }
        }

        @Override
        public boolean isCritical() {
            return isCritical;
        }

        @Override
        public String name() {
            return name;
        }
    }

    @TestConfiguration
    static class FailingListeners {
        @Bean
        Switchable critical() {
            return new Switchable("TestCriticalListener", true);
        }

        @Bean
        Switchable nonCritical() {
            return new Switchable("TestNonCriticalListener", false);
        }
    }
}
