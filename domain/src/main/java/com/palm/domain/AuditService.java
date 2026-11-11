package com.palm.domain;

import com.palm.domain.model.AuditEvent;

import java.util.List;

public interface AuditService {

    /** Audit log, newest first; when transferId is not null only events of that transfer. */
    List<AuditEvent> getEvents(Long transferId);
}
