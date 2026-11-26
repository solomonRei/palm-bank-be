package com.palm.portfolio.repository;

import com.palm.portfolio.entity.PositionEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PositionRepository extends JpaRepository<PositionEntity, Long> {

    List<PositionEntity> findByAccountIdOrderByAssetCode(Long accountId);

    Optional<PositionEntity> findByAccountIdAndAssetCode(Long accountId, String assetCode);

    /** SELECT ... FOR UPDATE: serializes concurrent settlements touching the same position. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PositionEntity p where p.accountId = :accountId and p.assetCode = :assetCode")
    Optional<PositionEntity> findForUpdate(@Param("accountId") Long accountId, @Param("assetCode") String assetCode);
}
