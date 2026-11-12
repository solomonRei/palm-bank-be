package com.palm.domain;

import com.palm.domain.event.TransferEvent;
import com.palm.domain.event.TransferEventListener;
import com.palm.domain.event.TransferEventPublisher;
import com.palm.domain.event.TransferEventType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Observer pattern. */
class TransferEventPublisherTest {

    private final TransferEvent event = new TransferEvent(TransferEventType.ELIGIBILITY_CHECKED, 1L, null, null, "d", Instant.now());

    @Test
    void allSubscribersAreNotified() {
        TransferEventPublisher publisher = new TransferEventPublisher();
        Recording a = new Recording("a", false, false);
        Recording b = new Recording("b", false, false);
        publisher.subscribe(a);
        publisher.subscribe(b);

        publisher.publish(event);

        assertThat(a.received).containsExactly(event);
        assertThat(b.received).containsExactly(event);
        assertThat(publisher.subscriberNames()).containsExactly("a", "b");

        publisher.unsubscribe(b);
        publisher.publish(event);
        assertThat(b.received).hasSize(1);
        assertThat(a.received).hasSize(2);
    }

    @Test
    void nonCriticalFailureIsIsolated() {
        TransferEventPublisher publisher = new TransferEventPublisher();
        Recording failing = new Recording("stats", false, true);
        Recording audit = new Recording("audit", true, false);
        publisher.subscribe(failing);
        publisher.subscribe(audit);

        publisher.publish(event);

        assertThat(audit.received).hasSize(1);
        assertThat(publisher.listenerFailureCount()).isEqualTo(1);
    }

    @Test
    void criticalFailurePropagatesSoTheTransactionRollsBack() {
        TransferEventPublisher publisher = new TransferEventPublisher();
        publisher.subscribe(new Recording("audit", true, true));
        assertThatThrownBy(() -> publisher.publish(event)).isInstanceOf(IllegalStateException.class);
    }

    private static final class Recording implements TransferEventListener {
        final List<TransferEvent> received = new ArrayList<>();
        final String name;
        final boolean critical;
        final boolean fail;

        Recording(String name, boolean critical, boolean fail) {
            this.name = name;
            this.critical = critical;
            this.fail = fail;
        }

        @Override
        public void onEvent(TransferEvent e) {
            if (fail) throw new IllegalStateException(name + " failed");
            received.add(e);
        }

        @Override
        public boolean isCritical() {
            return critical;
        }

        @Override
        public String name() {
            return name;
        }
    }
}
