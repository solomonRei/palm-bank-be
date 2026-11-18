package com.palm.service.mappers;

import com.palm.domain.model.AuditEvent;
import com.palm.persistence.model.AuditEventEntity;
import org.springframework.stereotype.Component;

@Component
public class AuditMapper {

    public AuditEvent toModel(AuditEventEntity e) {
        return new AuditEvent(e.getId(), e.getAction(), e.getTransferId(), e.getOccurredAt(), e.getDescription());
    }
}
