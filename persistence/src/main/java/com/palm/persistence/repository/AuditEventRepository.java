package com.palm.persistence.repository;

import com.palm.persistence.model.AuditEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditEventRepository extends JpaRepository<AuditEventEntity, Long> {

    List<AuditEventEntity> findAllByOrderByIdDesc();

    List<AuditEventEntity> findAllByTransferIdOrderByIdDesc(Long transferId);
}
