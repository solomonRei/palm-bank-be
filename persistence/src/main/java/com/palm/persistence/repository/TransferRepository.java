package com.palm.persistence.repository;

import com.palm.domain.model.TransferStatus;
import com.palm.persistence.model.TransferEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface TransferRepository extends JpaRepository<TransferEntity, Long> {

    /** Serialises concurrent check/execute calls for the same request. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TransferEntity t where t.id = :id")
    Optional<TransferEntity> findForUpdate(@Param("id") Long id);

    List<TransferEntity> findAllByOrderByIdDesc();

    @Query("""
            select coalesce(sum(t.quantity), 0) from TransferEntity t
            where t.fromAccountId = :accountId and t.assetCode = :assetCode
              and t.status = com.palm.domain.model.TransferStatus.COMPLETED and t.executedAt >= :since""")
    BigDecimal sumExecutedOutgoingSince(@Param("accountId") Long accountId, @Param("assetCode") String assetCode,
                                        @Param("since") Instant since);

    @Query("""
            select t.id from TransferEntity t
            where t.fromAccountId = :fromId and t.toAccountId = :toId and t.assetCode = :assetCode
              and t.quantity = :quantity and t.status = com.palm.domain.model.TransferStatus.COMPLETED
              and t.executedAt >= :since and (:excludeId is null or t.id <> :excludeId)
            order by t.executedAt desc""")
    List<Long> findExecutedDuplicates(@Param("fromId") Long fromId, @Param("toId") Long toId,
                                      @Param("assetCode") String assetCode, @Param("quantity") BigDecimal quantity,
                                      @Param("since") Instant since, @Param("excludeId") Long excludeId);

    List<TransferEntity> findAllByStatusOrderByIdDesc(TransferStatus status);
}
