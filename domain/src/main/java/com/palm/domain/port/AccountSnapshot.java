package com.palm.domain.port;

import com.palm.domain.model.AccountStatus;
import com.palm.domain.model.AccountType;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Read-only view of an account used by eligibility rules. Every {@link AccountDataPort}
 * implementation must return this shape regardless of where the data came from.
 *
 * @param holdings asset code -> available quantity
 * @param profile  ownership data (registration type, owners, restrictions); {@link AccountProfile#unknown()}
 *                 when the source does not provide it
 */
public record AccountSnapshot(Long id,
                              String ownerAlias,
                              AccountType type,
                              AccountStatus status,
                              String settlementCurrency,
                              Map<String, BigDecimal> holdings,
                              AccountProfile profile) {

    public AccountSnapshot {
        holdings = Map.copyOf(holdings);
        profile = profile == null ? AccountProfile.unknown() : profile;
    }

    public AccountSnapshot(Long id, String ownerAlias, AccountType type, AccountStatus status,
                           String settlementCurrency, Map<String, BigDecimal> holdings) {
        this(id, ownerAlias, type, status, settlementCurrency, holdings, AccountProfile.unknown());
    }

    public BigDecimal availableQuantity(String assetCode) {
        return holdings.getOrDefault(assetCode, BigDecimal.ZERO);
    }

    public boolean holds(String assetCode) {
        return holdings.containsKey(assetCode);
    }
}
