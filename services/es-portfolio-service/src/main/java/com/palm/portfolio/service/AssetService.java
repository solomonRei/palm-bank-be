package com.palm.portfolio.service;

import com.palm.portfolio.entity.AssetEntity;
import com.palm.portfolio.entity.AssetStatus;
import com.palm.portfolio.entity.AssetType;
import com.palm.portfolio.repository.AssetRepository;
import com.palm.portfolio.web.dto.AssetUpsertRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AssetService {

    private final AssetRepository assetRepository;

    @Transactional(readOnly = true)
    public List<AssetEntity> findAll() {
        return assetRepository.findAll(Sort.by("type", "code"));
    }

    @Transactional(readOnly = true)
    public AssetEntity get(String code) {
        return assetRepository.findById(code).orElseThrow(() -> PortfolioException.assetNotFound(code));
    }

    /** Creates or updates an asset (used by the quote seed script). Null status/price keep the current value. */
    @Transactional
    public AssetEntity upsert(String code, AssetUpsertRequest request) {
        AssetEntity asset = assetRepository.findById(code).orElseGet(() -> {
            AssetEntity created = new AssetEntity();
            created.setCode(code);
            return created;
        });
        asset.setType(request.type());
        asset.setName(request.name());
        asset.setCurrency(request.currency().toUpperCase(Locale.ROOT));
        asset.setQuantityScale(request.quantityScale());
        if (request.status() != null) {
            asset.setStatus(request.status());
        }
        if (request.type() == AssetType.CASH) {
            asset.setLastPrice(BigDecimal.ONE);
        } else if (request.lastPrice() != null) {
            asset.setLastPrice(request.lastPrice());
        }
        if (request.priceAsOf() != null) {
            asset.setPriceAsOf(request.priceAsOf());
            if (request.type() != AssetType.CASH && request.lastPrice() != null) {
                asset.setLastTradeAt(request.priceAsOf());
            }
        }
        if (request.exchange() != null && !request.exchange().isBlank()) {
            asset.setExchange(request.exchange().toUpperCase(Locale.ROOT));
        }
        return assetRepository.save(asset);
    }

    @Transactional
    public AssetEntity changeStatus(String code, AssetStatus status) {
        AssetEntity asset = get(code);
        asset.setStatus(status);
        return asset;
    }
}
