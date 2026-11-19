package com.palm.api.responses;

import com.palm.domain.model.AuditEvent;

import java.time.Instant;

public record AuditEventResponse(Long id, String action, Long transferId, Instant occurredAt, String description) {
    public static AuditEventResponse from(AuditEvent e) {
        return new AuditEventResponse(e.getId(), e.getAction(), e.getTransferId(), e.getOccurredAt(), e.getDescription());
    }
}
