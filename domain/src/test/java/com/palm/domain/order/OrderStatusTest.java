package com.palm.domain.order;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderStatusTest {

    @Test
    void happyPath() {
        OrderStatus s = OrderStatus.DRAFT;
        for (OrderStatus next : new OrderStatus[]{OrderStatus.ELIGIBLE, OrderStatus.QUEUED, OrderStatus.PROCESSING,
                OrderStatus.COMPLETED, OrderStatus.RETURNED}) {
            s.assertCanTransitionTo(next);
            s = next;
        }
        assertThat(s.isTerminal()).isTrue();
    }

    @Test
    void cannotCancelOrResubmitAfterQueue() {
        assertThat(OrderStatus.QUEUED.isCancelable()).isFalse();
        assertThatThrownBy(() -> OrderStatus.QUEUED.assertCanTransitionTo(OrderStatus.CANCELED))
                .isInstanceOf(IllegalOrderTransitionException.class);
        assertThatThrownBy(() -> OrderStatus.INELIGIBLE.assertCanTransitionTo(OrderStatus.QUEUED))
                .isInstanceOf(IllegalOrderTransitionException.class);
    }

    @Test
    void transactionMapping() {
        assertThat(TransactionStatus.SENT_TO_CLEARING.orderStatusFor(OrderStatus.QUEUED)).isEqualTo(OrderStatus.PROCESSING);
        assertThat(TransactionStatus.SETTLED.orderStatusFor(OrderStatus.PROCESSING)).isEqualTo(OrderStatus.COMPLETED);
        assertThat(TransactionStatus.RETURNED.orderStatusFor(OrderStatus.PROCESSING)).isEqualTo(OrderStatus.REJECTED);
        assertThat(TransactionStatus.RETURNED.orderStatusFor(OrderStatus.COMPLETED)).isEqualTo(OrderStatus.RETURNED);
        assertThat(TransactionStatus.RETURNED.undoesOrder()).isTrue();
    }
}
