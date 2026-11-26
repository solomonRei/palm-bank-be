package com.palm.portfolio.service;

import com.palm.portfolio.entity.AssetEntity;
import com.palm.portfolio.entity.AssetType;
import com.palm.portfolio.entity.PositionEntity;
import com.palm.portfolio.market.MarketSessionCalculator;
import com.palm.portfolio.repository.AssetRepository;
import com.palm.portfolio.repository.PositionRepository;
import com.palm.portfolio.web.dto.PositionResponse;
import com.palm.portfolio.web.dto.ValuationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PositionService {

    private final PositionRepository positionRepository;
    private final AssetRepository assetRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<PositionResponse> positions(Long accountId) {
        return positions(accountId, PriceBasis.LAST);
    }

    @Transactional(readOnly = true)
    public List<PositionResponse> positions(Long accountId, PriceBasis basis) {
        List<PositionEntity> positions = positionRepository.findByAccountIdOrderByAssetCode(accountId);
        Map<String, AssetEntity> assets = assetRepository.findAllById(
                        positions.stream().map(PositionEntity::getAssetCode).toList())
                .stream().collect(Collectors.toMap(AssetEntity::getCode, Function.identity()));
        return positions.stream()
                .map(p -> toResponse(p, assets.get(p.getAssetCode()), basis))
                .sorted(Comparator.comparing(PositionResponse::assetType).thenComparing(PositionResponse::assetCode))
                .toList();
    }

    @Transactional(readOnly = true)
    public ValuationResponse valuation(Long accountId, PriceBasis basis) {
        PriceBasis priceBasis = basis == null ? PriceBasis.EOD : basis;
        List<PositionResponse> positions = positions(accountId, priceBasis);
        Map<String, BigDecimal> totals = new TreeMap<>();
        for (PositionResponse p : positions) {
            if (p.marketValue() != null) {
                totals.merge(p.currency(), p.marketValue(), BigDecimal::add);
            }
        }
        totals.replaceAll((currency, total) -> total.setScale(2, RoundingMode.HALF_UP));
        return new ValuationResponse(accountId, priceBasis, positions, totals, clock.instant());
    }

    /** Administrative set of a position (seeding / test setup). */
    @Transactional
    public PositionResponse setQuantity(Long accountId, String assetCode, BigDecimal quantity) {
        AssetEntity asset = assetRepository.findById(assetCode)
                .orElseThrow(() -> PortfolioException.assetNotFound(assetCode));
        SettlementService.requireScale(asset, quantity);
        PositionEntity position = positionRepository.findForUpdate(accountId, assetCode)
                .orElseGet(() -> new PositionEntity(accountId, assetCode, BigDecimal.ZERO));
        position.setQuantity(quantity);
        return toResponse(positionRepository.saveAndFlush(position), asset);
    }

    static PositionResponse toResponse(PositionEntity p, AssetEntity asset) {
        return toResponse(p, asset, PriceBasis.LAST);
    }

    static PositionResponse toResponse(PositionEntity p, AssetEntity asset, PriceBasis basis) {
        BigDecimal price;
        LocalDate priceDate;
        if (asset.getType() == AssetType.CASH) {
            price = BigDecimal.ONE;
            priceDate = null;
        } else if (basis == PriceBasis.EOD && asset.getEodClose() != null) {
            price = asset.getEodClose();
            priceDate = asset.getEodDate();
        } else {
            price = asset.getLastPrice();
            Instant at = asset.getLastTradeAt() != null ? asset.getLastTradeAt() : asset.getPriceAsOf();
            priceDate = MarketSessionCalculator.tradingDateOf(at);
        }
        BigDecimal marketValue = price == null ? null
                : p.getQuantity().multiply(price).setScale(2, RoundingMode.HALF_UP);
        return new PositionResponse(p.getAssetCode(), asset.getType(), p.getQuantity(), asset.effectivePrice(),
                price, priceDate, marketValue, asset.getCurrency());
    }
}
