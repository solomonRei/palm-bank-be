package com.palm.portfolio.repository;

import com.palm.portfolio.entity.SettlementEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface SettlementRepository extends JpaRepository<SettlementEntity, Long> {

    Optional<SettlementEntity> findByTransferRef(String transferRef);

    @Query("""
            select s from SettlementEntity s
            where (s.fromAccountId = :accountId or s.toAccountId = :accountId)
              and s.settledAt >= :since
            order by s.settledAt desc, s.id desc
            """)
    List<SettlementEntity> findByAccountSince(@Param("accountId") Long accountId, @Param("since") Instant since);
}
