package com.palm.service.listeners;

import com.palm.domain.event.TransferEvent;
import com.palm.domain.event.TransferEventListener;
import com.palm.persistence.model.AuditEventEntity;
import com.palm.persistence.repository.AuditEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Observer: writes the mandatory audit record. Marked critical - it runs in the publisher's
 * transaction and a failure aborts the whole operation, so no business change is committed
 * without its audit entry.
 */
@Component
@RequiredArgsConstructor
public class AuditListener implements TransferEventListener {

    private final AuditEventRepository auditEventRepository;

    @Override
    public void onEvent(TransferEvent event) {
        AuditEventEntity entity = new AuditEventEntity();
        entity.setAction(event.decision() == null ? event.type().name() : event.type().name() + ":" + event.decision());
        entity.setTransferId(event.transferId());
        entity.setOccurredAt(event.occurredAt());
        String description = event.description();
        entity.setDescription(description.length() > 1000 ? description.substring(0, 1000) : description);
        auditEventRepository.save(entity);
    }

    @Override
    public boolean isCritical() {
        return true;
    }

    @Override
    public String name() {
        return "AuditListener";
    }
}
