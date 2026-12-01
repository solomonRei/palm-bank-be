package com.palm.eligibility.service;

import com.palm.domain.event.TransferEvent;
import com.palm.domain.event.TransferEventPublisher;
import com.palm.domain.event.TransferEventType;
import com.palm.domain.order.OrderStatus;
import com.palm.eligibility.persistence.OrderEntity;
import com.palm.eligibility.persistence.OrderLegEntity;
import com.palm.eligibility.persistence.OrderStatusHistoryEntity;
import com.palm.eligibility.persistence.OrderStatusHistoryRepository;
import com.palm.messaging.Topology;
import com.palm.messaging.contract.Contracts.OrderStatusChanged;
import com.palm.messaging.contract.Contracts.OrderSubmitted;
import com.palm.messaging.outbox.OutboxWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

/**
 * Everything that must happen together with an order status change, in the same transaction:
 * history row, audit (Observer), and the outbox message for the bus (Transactional Outbox).
 */
@Component
@RequiredArgsConstructor
public class OrderEvents {

    private final OrderStatusHistoryRepository history;
    private final OutboxWriter outbox;
    private final TransferEventPublisher observers;
    private final Clock clock;

    /** Records a change already applied with {@link OrderEntity#moveTo}; a no-op for X -> X. */
    public void statusChanged(OrderEntity o, OrderStatus previous, String source, String note) {
        if (previous == o.getStatus()) {
            return;
        }
        Instant now = clock.instant();
        history.save(new OrderStatusHistoryEntity(o.getId(), previous, o.getStatus(), source, note, now));
        outbox.enqueue(Topology.EVENTS, Topology.RK_ORDER_STATUS + o.getStatus().name().toLowerCase(),
                OrderStatusChanged.TYPE, ref(o), new OrderStatusChanged(o.getId(), o.getOrderRef(),
                        o.getOrderType().name(), o.getStatus().name(), previous == null ? null : previous.name(),
                        o.getFromAccountId(), o.getToAccountId(), o.getAssetCode(), o.getQuantity(), o.getCreatedBy(),
                        o.getReasonCode(), o.getReason(), now));
        observers.publish(new TransferEvent(TransferEventType.ORDER_STATUS_CHANGED, o.getId(), null, null,
                previous + " -> " + o.getStatus() + " (" + source + ")" + (note == null ? "" : ": " + note), now));
    }

    /** First status of a new order (DRAFT) - history only, nobody listens for drafts. */
    public void created(OrderEntity o) {
        history.save(new OrderStatusHistoryEntity(o.getId(), null, o.getStatus(), "API", "created by " + com.palm.eligibility.service.OrderService.by(o.getCreatedBy(), o.getImpersonatedBy()),
                o.getCreatedAt()));
    }

    /** Command to EsPortfolio: execute the order. */
    public void submitted(OrderEntity o, java.util.List<OrderLegEntity> legs) {
        // an order of several transactions carries them all; EsPortfolio settles them together or not at all
        java.util.List<OrderSubmitted.Leg> wireLegs = legs.size() > 1 ? legs.stream()
                .map(l -> new OrderSubmitted.Leg(l.getLegRef(), l.getOrderType().name(), l.getAssetCode(),
                        l.getQuantity())).toList() : null;
        outbox.enqueue(Topology.COMMANDS, Topology.RK_ORDER_SUBMIT, OrderSubmitted.TYPE, o.getOrderRef(),
                new OrderSubmitted(o.getId(), o.getOrderRef(), o.getOrderType().name(), o.getFromAccountId(),
                        o.getToAccountId(), o.getAssetCode(), o.getQuantity(),
                        o.getCategory() == null ? "STANDARD" : o.getCategory(), o.getBankRelationshipId(),
                        o.getBankLast4(), o.getSubmittedAt(), wireLegs));
        observers.publish(new TransferEvent(TransferEventType.ORDER_SUBMITTED, o.getId(), null, null,
                "Queued " + o.getOrderRef() + " (" + o.getOrderType()
                        + (wireLegs == null ? "" : ", " + wireLegs.size() + " transactions") + ") for execution",
                clock.instant()));
    }

    private static String ref(OrderEntity o) {
        return o.getOrderRef() == null ? "ORD-" + o.getId() : o.getOrderRef();
    }
}
