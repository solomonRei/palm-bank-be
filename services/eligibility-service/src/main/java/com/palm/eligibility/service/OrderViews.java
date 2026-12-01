package com.palm.eligibility.service;

import com.palm.domain.order.OrderStatus;
import com.palm.eligibility.persistence.AuditEventRepository;
import com.palm.eligibility.persistence.OrderEntity;
import com.palm.eligibility.persistence.OrderLegEntity;
import com.palm.eligibility.persistence.OrderLegRepository;
import com.palm.eligibility.persistence.OrderStatusHistoryRepository;
import com.palm.eligibility.web.dto.Dtos.HistoryItem;
import com.palm.eligibility.web.dto.Dtos.LegView;
import com.palm.eligibility.web.dto.Dtos.OrderView;
import com.palm.eligibility.web.dto.Dtos.StatusChange;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

@Component
@RequiredArgsConstructor
public class OrderViews {

    private final OrderMapper mapper;
    private final OrderStatusHistoryRepository statusHistory;
    private final AuditEventRepository audit;
    private final com.palm.eligibility.persistence.DocumentOverrideRepository overrides;
    private final OrderLegRepository legRepository;

    /** Transactions of the order; an order stored without legs (older rows, tests) shows itself as one. */
    public List<OrderLegEntity> legs(OrderEntity e) {
        List<OrderLegEntity> legs = e.getId() == null ? List.of() : legRepository.findByOrderIdOrderByLegNoAsc(e.getId());
        if (!legs.isEmpty() || e.getAssetCode() == null || e.getQuantity() == null) {
            return legs;
        }
        OrderLegEntity only = new OrderLegEntity(e.getId(), 1, e.getOrderRef(), e.getOrderType(), e.getAssetCode(),
                e.getQuantity());
        only.setLastDecision(e.getLastDecision());
        only.setLastResult(e.getLastResult());
        only.setTransactionId(e.getTransactionId());
        only.setTransactionStatus(e.getTransactionStatus());
        only.setReasonCode(e.getReasonCode());
        only.setReason(e.getReason());
        return List.of(only);
    }

    private LegView leg(OrderLegEntity l) {
        return new LegView(l.getLegNo(), l.getLegRef(), l.getOrderType() == null ? null : l.getOrderType().name(),
                l.getAssetCode(), l.getQuantity(), l.getLastDecision(), mapper.fromJson(l.getLastResult()),
                l.getTransactionId(), l.getTransactionStatus(), l.getReasonCode(), l.getReason());
    }

    public OrderView view(OrderEntity e, boolean withHistory) {
        OrderStatus status = e.getStatus();
        List<String> next = Arrays.stream(OrderStatus.values()).filter(status::canTransitionTo)
                .filter(s -> s != status).map(Enum::name).toList();
        List<StatusChange> changes = withHistory ? statusHistory.findByOrderIdOrderByIdAsc(e.getId()).stream()
                .map(h -> new StatusChange(h.getFromStatus() == null ? null : h.getFromStatus().name(),
                        h.getToStatus().name(), h.getSource(), h.getNote(), h.getOccurredAt())).toList() : null;
        List<HistoryItem> events = withHistory ? audit.findByTransferIdOrderByIdAsc(e.getId()).stream()
                .map(a -> new HistoryItem(a.getAction(), a.getDescription(), a.getOccurredAt())).toList() : null;
        return new OrderView(e.getId(), e.getOrderRef(), e.getOrderType().name(), e.getFromAccountId(),
                e.getToAccountId(), e.getAssetCode(), e.getQuantity(), status.name(), e.getCreatedBy(),
                e.getCreatedAt(), e.getUpdatedAt(), e.getCategory(), e.getBankRelationshipId(), e.getBankLast4(),
                e.getIraTaxYear(), e.isApprovalRequired(), e.getApprovedBy(), e.getApprovedAt(), e.getSubmittedAt(),
                e.getCompletedAt(), e.getTransactionId(), e.getTransactionStatus(), e.getReasonCode(), e.getReason(),
                e.getExpectedSettlementAt(), next, mapper.fromJson(e.getLastResult()), changes, events, e.getImpersonatedBy(),
                e.getApprovedByImpersonator(),
                withHistory ? overrides.findByOrderIdAndRevokedAtIsNullOrderByIdAsc(e.getId()).stream()
                        .map(o -> new com.palm.eligibility.web.dto.Dtos.DocumentOverrideView(o.getId(),
                                o.getConditionCode(), o.getReason(), o.getGrantedBy(), o.getImpersonatedBy(),
                                o.getGrantedAt())).toList() : List.of(),
                legs(e).stream().map(this::leg).toList());
    }
}
