package com.palm.alert.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlertDeliveryRepository extends JpaRepository<AlertDeliveryEntity, Long> {
    List<AlertDeliveryEntity> findByAlertIdOrderByIdAsc(Long alertId);
}
