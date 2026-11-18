package com.palm.service;

import com.palm.domain.AuditService;
import com.palm.domain.model.AuditEvent;
import com.palm.persistence.repository.AuditEventRepository;
import com.palm.service.mappers.AuditMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AuditServiceImpl implements AuditService {

    private final AuditEventRepository auditEventRepository;
    private final AuditMapper auditMapper;

    @Override
    @Transactional(readOnly = true)
    public List<AuditEvent> getEvents(Long transferId) {
        return (transferId == null
                ? auditEventRepository.findAllByOrderByIdDesc()
                : auditEventRepository.findAllByTransferIdOrderByIdDesc(transferId))
                .stream().map(auditMapper::toModel).toList();
    }
}
