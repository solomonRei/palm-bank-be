package com.palm.domain.model;

import lombok.Value;

import java.time.Instant;

@Value
public class AuditEvent {
    Long id;
    String action;
    Long transferId;
    Instant occurredAt;
    String description;
}
