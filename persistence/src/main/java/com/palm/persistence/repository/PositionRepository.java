package com.palm.persistence.repository;

import com.palm.persistence.model.PositionEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PositionRepository extends JpaRepository<PositionEntity, Long> {

    /** SELECT ... FOR UPDATE: the row stays locked until the settlement transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PositionEntity p where p.account.id = :accountId and p.asset.code = :assetCode")
    Optional<PositionEntity> findForUpdate(@Param("accountId") Long accountId, @Param("assetCode") String assetCode);
}
