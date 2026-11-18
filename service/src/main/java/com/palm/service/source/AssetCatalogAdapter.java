package com.palm.service.source;

import com.palm.domain.model.Asset;
import com.palm.domain.port.AssetCatalog;
import com.palm.persistence.repository.AssetRepository;
import com.palm.service.mappers.AssetMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class AssetCatalogAdapter implements AssetCatalog {

    private final AssetRepository assetRepository;
    private final AssetMapper assetMapper;

    @Override
    public Optional<Asset> findByCode(String code) {
        return code == null ? Optional.empty() : assetRepository.findById(code).map(assetMapper::toModel);
    }
}
