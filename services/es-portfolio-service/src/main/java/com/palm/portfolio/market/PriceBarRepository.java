package com.palm.portfolio.market;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PriceBarRepository extends JpaRepository<PriceBarEntity, Long> {

    List<PriceBarEntity> findByAssetCodeAndBarDateBetweenOrderByBarDate(String assetCode, LocalDate from, LocalDate to);

    Optional<PriceBarEntity> findByAssetCodeAndBarDate(String assetCode, LocalDate barDate);

    List<PriceBarEntity> findTop2ByAssetCodeOrderByBarDateDesc(String assetCode);
}
