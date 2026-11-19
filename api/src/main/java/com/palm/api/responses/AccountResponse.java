package com.palm.api.responses;

import com.palm.domain.model.Account;
import com.palm.domain.model.AccountStatus;
import com.palm.domain.model.AccountType;
import com.palm.domain.model.AssetType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

public record AccountResponse(Long id,
                              String accountNum,
                              String ownerAlias,
                              AccountType type,
                              Set<AssetType> acceptedAssetTypes,
                              AccountStatus status,
                              String settlementCurrency,
                              List<PositionResponse> positions,
                              Instant createdAt) {

    public record PositionResponse(String assetCode, AssetType assetType, BigDecimal quantity) {
    }

    public static AccountResponse from(Account a) {
        return new AccountResponse(a.getId(), a.getAccountNum(), a.getOwnerAlias(), a.getType(),
                a.getType().supportedAssets(), a.getStatus(), a.getSettlementCurrency(),
                a.getPositions().stream()
                        .map(p -> new PositionResponse(p.getAssetCode(), p.getAssetType(), p.getQuantity().stripTrailingZeros()))
                        .toList(),
                a.getCreatedAt());
    }
}
