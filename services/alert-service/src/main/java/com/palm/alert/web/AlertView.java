package com.palm.alert.web;

import com.palm.alert.model.AlertStatus;
import com.palm.alert.model.AlertType;
import com.palm.alert.model.Channel;
import com.palm.alert.model.DeliveryStatus;
import com.palm.alert.model.Severity;
import com.palm.alert.persistence.AlertDeliveryEntity;
import com.palm.alert.persistence.AlertEntity;

import java.time.Instant;
import java.util.List;

/** API view of an alert; {@code deliveries} is null in list responses. */
public record AlertView(Long id, AlertType type, Severity severity, AlertStatus status, Long accountId, Long partyId,
                        String orderRef, String title, String message, Instant createdAt, String acknowledgedBy,
                        Instant acknowledgedAt, Instant resolvedAt, List<DeliveryView> deliveries) {

    public record DeliveryView(Long partyId, Channel channel, String destination, DeliveryStatus status, String reason,
                               Instant sentAt) {
        static DeliveryView of(AlertDeliveryEntity d) {
            return new DeliveryView(d.getPartyId(), d.getChannel(), d.getDestination(), d.getStatus(), d.getReason(),
                    d.getSentAt());
        }
    }

    public static AlertView of(AlertEntity a, List<AlertDeliveryEntity> deliveries) {
        return new AlertView(a.getId(), a.getType(), a.getSeverity(), a.getStatus(), a.getAccountId(), a.getPartyId(),
                a.getOrderRef(), a.getTitle(), a.getMessage(), a.getCreatedAt(), a.getAcknowledgedBy(),
                a.getAcknowledgedAt(), a.getResolvedAt(),
                deliveries == null ? null : deliveries.stream().map(DeliveryView::of).toList());
    }
}
