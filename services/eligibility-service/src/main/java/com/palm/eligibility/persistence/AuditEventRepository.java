package com.palm.eligibility.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditEventRepository extends JpaRepository<AuditEventEntity, Long> {
    List<AuditEventEntity> findAllByOrderByIdDesc();

    List<AuditEventEntity> findByTransferIdOrderByIdAsc(Long transferId);
}
