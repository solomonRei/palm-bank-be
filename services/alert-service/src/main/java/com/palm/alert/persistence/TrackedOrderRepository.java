package com.palm.alert.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface TrackedOrderRepository extends JpaRepository<TrackedOrderEntity, String> {

    @Query("select o from TrackedOrderEntity o where o.terminal = false and o.delayAlerted = false and o.queuedAt is not null")
    List<TrackedOrderEntity> findOpenNotAlerted();
}
