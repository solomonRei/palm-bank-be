package com.palm.persistence.repository;

import com.palm.persistence.model.AssetEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AssetRepository extends JpaRepository<AssetEntity, String> {
    List<AssetEntity> findAllByOrderByTypeAscCodeAsc();
}
