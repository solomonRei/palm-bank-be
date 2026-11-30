package com.palm.eligibility.adapter;

import com.palm.domain.model.Asset;
import com.palm.domain.model.AssetStatus;
import com.palm.domain.model.AssetType;
import com.palm.domain.port.AssetCatalog;
import com.palm.eligibility.client.PortfolioClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Adapter: the EsPortfolio asset catalog (with the last quote) as the domain {@link AssetCatalog}. */
@Component
@RequiredArgsConstructor
public class RemoteAssetCatalog implements AssetCatalog {

    private final PortfolioClient portfolio;

    @Override
    public Optional<Asset> findByCode(String code) {
        if (code == null || code.isBlank()) return Optional.empty();
        return portfolio.findAsset(code).map(a -> new Asset(a.code(), AssetType.valueOf(a.type()), a.name(),
                a.currency(), a.quantityScale(), AssetStatus.valueOf(a.status()), a.lastPrice(), a.priceAsOf()));
    }
}
