package com.palm.portfolio.rebalance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RebalanceTradeRepository extends JpaRepository<RebalanceTradeEntity, Long> {
    List<RebalanceTradeEntity> findByBatchRefOrderById(String batchRef);
}
