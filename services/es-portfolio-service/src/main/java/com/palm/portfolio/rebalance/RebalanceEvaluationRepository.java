package com.palm.portfolio.rebalance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RebalanceEvaluationRepository extends JpaRepository<RebalanceEvaluationEntity, Long> {
    List<RebalanceEvaluationEntity> findTop50ByAccountIdOrderByIdDesc(Long accountId);
}
