package com.palm.portfolio.rebalance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ModelPortfolioRepository extends JpaRepository<ModelPortfolioEntity, Long> {
    Optional<ModelPortfolioEntity> findByNameIgnoreCase(String name);
}
