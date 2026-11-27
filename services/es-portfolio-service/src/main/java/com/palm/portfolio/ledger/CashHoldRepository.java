package com.palm.portfolio.ledger;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface CashHoldRepository extends JpaRepository<CashHoldEntity, Long> {

    List<CashHoldEntity> findByAccountIdAndReleaseAtAfterOrderByReleaseAt(Long accountId, Instant at);
}
