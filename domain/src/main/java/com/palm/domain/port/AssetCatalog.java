package com.palm.domain.port;

import com.palm.domain.model.Asset;

import java.util.Optional;

public interface AssetCatalog {
    Optional<Asset> findByCode(String code);
}
