package com.palm.portfolio.repository;

import com.palm.portfolio.entity.AssetEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssetRepository extends JpaRepository<AssetEntity, String> {
}
