package com.palm.alert.persistence;

import com.palm.alert.model.AlertStatus;
import com.palm.alert.model.AlertType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;

public interface AlertRepository extends JpaRepository<AlertEntity, Long>, JpaSpecificationExecutor<AlertEntity> {

    boolean existsByDedupKey(String dedupKey);

    List<AlertEntity> findByOrderRefAndTypeAndStatusNot(String orderRef, AlertType type, AlertStatus status);
}
