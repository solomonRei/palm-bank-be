package com.palm.eligibility.listener;

import com.palm.domain.event.TransferEvent;
import com.palm.domain.event.TransferEventListener;
import com.palm.eligibility.persistence.AuditEventEntity;
import com.palm.eligibility.persistence.AuditEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Observer: mandatory audit record, written in the business transaction (critical listener). */
@Component
@RequiredArgsConstructor
public class AuditListener implements TransferEventListener {

    private final AuditEventRepository repository;

    @Override
    public void onEvent(TransferEvent event) {
        AuditEventEntity e = new AuditEventEntity();
        e.setTransferId(event.transferId());
        e.setAction(event.decision() == null ? event.type().name() : event.type().name() + ":" + event.decision());
        String d = event.description();
        e.setDescription(d.length() > 1000 ? d.substring(0, 1000) : d);
        e.setOccurredAt(event.occurredAt());
        repository.save(e);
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
