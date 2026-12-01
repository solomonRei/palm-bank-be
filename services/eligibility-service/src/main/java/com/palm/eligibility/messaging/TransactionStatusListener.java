package com.palm.eligibility.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.domain.order.OrderStatus;
import com.palm.domain.order.TransactionStatus;
import com.palm.eligibility.persistence.OrderEntity;
import com.palm.eligibility.persistence.OrderLegEntity;
import com.palm.eligibility.persistence.OrderLegRepository;
import com.palm.eligibility.persistence.OrderRepository;
import com.palm.eligibility.service.OrderEvents;
import com.palm.eligibility.service.OrderService;
import com.palm.messaging.EventEnvelope;
import com.palm.messaging.Topology;
import com.palm.messaging.contract.Contracts.TransactionStatusChanged;
import com.palm.messaging.inbox.InboxGuard;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Consumer of EsPortfolio's {@code TransactionStatusChanged}: moves the order along its state machine
 * ({@link TransactionStatus#orderStatusFor}), records history, publishes {@code OrderStatusChanged}
 * and compensates (releases a one-time LOA) when the money did not move.
 * <p>
 * Idempotent (inbox) and tolerant: events about unknown orders and stale events that the state
 * machine does not allow (e.g. PENDING after SETTLED) are logged and acknowledged.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TransactionStatusListener {

    static final String CONSUMER = "eligibility.transactions";
    static final String SOURCE = "ES_PORTFOLIO";
    /** Informational reason of EsPortfolio: received outside business hours, processed at the next window. */
    static final String AWAITING_BUSINESS_HOURS = "AWAITING_BUSINESS_HOURS";

    private final InboxGuard inbox;
    private final OrderRepository orders;
    private final OrderLegRepository legRepository;
    private final OrderEvents orderEvents;
    private final OrderService orderService;
    private final ObjectMapper mapper;

    @RabbitListener(queues = Topology.ELIGIBILITY_TRANSACTIONS)
    @Transactional
    public void onMessage(EventEnvelope envelope) {
        if (!TransactionStatusChanged.TYPE.equals(envelope.type()) || !inbox.firstTime(envelope.messageId(), CONSUMER)) {
            return;
        }
        handle(mapper.convertValue(envelope.payload(), TransactionStatusChanged.class));
    }

    /**
     * Status of an order of several transactions: a refusal of any transaction decides it (EsPortfolio rejects
     * them together); otherwise it is SETTLED once all of them are, and in progress until then.
     */
    static TransactionStatus aggregate(List<OrderLegEntity> legs) {
        List<TransactionStatus> all = legs.stream().map(l -> l.getTransactionStatus() == null
                ? TransactionStatus.PENDING : TransactionStatus.valueOf(l.getTransactionStatus())).toList();
        for (TransactionStatus bad : List.of(TransactionStatus.FAILED, TransactionStatus.REJECTED, TransactionStatus.RETURNED)) {
            if (all.contains(bad)) {
                return bad;
            }
        }
        if (all.stream().allMatch(s -> s == TransactionStatus.SETTLED)) {
            return TransactionStatus.SETTLED;
        }
        return all.contains(TransactionStatus.SENT_TO_CLEARING) ? TransactionStatus.SENT_TO_CLEARING
                : TransactionStatus.PENDING;
    }

    /** Applies one transaction event; package-visible for tests. */
    public void handle(TransactionStatusChanged event) {
        Optional<OrderEntity> found = event.orderId() == null ? Optional.empty() : orders.findForUpdate(event.orderId());
        if (found.isEmpty()) {
            log.warn("Transaction {} refers to unknown order {} ({}), skipped", event.transactionId(), event.orderId(),
                    event.orderRef());
            return;
        }
        OrderEntity order = found.get();
        TransactionStatus own = TransactionStatus.valueOf(event.status());
        List<OrderLegEntity> legs = legRepository.findByOrderIdOrderByLegNoAsc(order.getId());
        legs.stream().filter(l -> l.getLegRef().equals(event.orderRef()) || (legs.size() == 1 && l.getLegNo() == 1))
                .findFirst().ifPresent(l -> {
                    l.setTransactionId(event.transactionId());
                    l.setTransactionStatus(own.name());
                    l.setReasonCode(event.reasonCode());
                    l.setReason(event.reason());
                });
        TransactionStatus tx = legs.size() > 1 ? aggregate(legs) : own;
        OrderStatus target = tx.orderStatusFor(order.getStatus());
        order.setTransactionId(event.transactionId());
        order.setTransactionStatus(tx.name());
        if (legs.size() > 1 && tx == TransactionStatus.PENDING && own != TransactionStatus.PENDING) {
            log.info("Order {}: transaction {} is {}, waiting for the other transactions", order.getOrderRef(),
                    event.orderRef(), own);
        }
        if (event.reasonCode() != null) {
            order.setReasonCode(event.reasonCode());
            order.setReason(event.reason());
        } else if (AWAITING_BUSINESS_HOURS.equals(order.getReasonCode())
                && legs.stream().noneMatch(l -> AWAITING_BUSINESS_HOURS.equals(l.getReasonCode()))) {
            order.setReasonCode(null);     // the business window opened, processing started
            order.setReason(null);
        }
        if (tx == TransactionStatus.PENDING || tx == TransactionStatus.SENT_TO_CLEARING) {
            if (event.expectedSettlementAt() != null && (order.getExpectedSettlementAt() == null
                    || event.expectedSettlementAt().isAfter(order.getExpectedSettlementAt()))) {
                order.setExpectedSettlementAt(event.expectedSettlementAt());   // the latest of the transactions
            }
        } else {
            order.setExpectedSettlementAt(null);
        }
        if (!order.getStatus().canTransitionTo(target) && order.getStatus() != target) {
            log.warn("Order {} is {}; transaction status {} ignored (out of order)", order.getOrderRef(),
                    order.getStatus(), tx);
            return;
        }
        OrderStatus previous = order.getStatus() == target ? target : order.moveTo(target, event.occurredAt());
        if (target == OrderStatus.COMPLETED) {
            order.setCompletedAt(event.occurredAt());
        }
        if (tx.undoesOrder()) {
            orderService.releaseLoa(order, "transaction " + tx + (event.reasonCode() == null ? "" : " " + event.reasonCode()));
        }
        orderEvents.statusChanged(order, previous, SOURCE, "transaction " + event.transactionId()
                + (legs.size() > 1 ? " (" + event.orderRef() + ")" : "") + " " + own
                + (event.reasonCode() == null ? "" : " " + event.reasonCode() + ": " + event.reason()));
    }
}
