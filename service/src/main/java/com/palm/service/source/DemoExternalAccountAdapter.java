package com.palm.service.source;

import com.palm.domain.model.AccountStatus;
import com.palm.domain.model.AccountType;
import com.palm.domain.port.AccountDataPort;
import com.palm.domain.port.AccountSnapshot;
import com.palm.service.source.external.DemoExternalAccountFeed;
import com.palm.service.source.external.ExternalAccountDto;
import com.palm.service.source.external.ExternalHoldingDto;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * PATTERN: Adapter (structural).
 * <p>
 * Converts the prepared external DTOs ({@link ExternalAccountDto}) into domain
 * {@link AccountSnapshot}s so that eligibility rules work unchanged with a different data source.
 */
public class DemoExternalAccountAdapter implements AccountDataPort {

    private final DemoExternalAccountFeed feed;

    public DemoExternalAccountAdapter(DemoExternalAccountFeed feed) {
        this.feed = feed;
    }

    @Override
    public Optional<AccountSnapshot> findAccount(Long accountId) {
        return feed.lookup(toExternalRef(accountId)).map(this::toSnapshot);
    }

    @Override
    public String sourceName() {
        return "demo-external";
    }

    static String toExternalRef(Long accountId) {
        return String.format("EXT-%07d", accountId);
    }

    AccountSnapshot toSnapshot(ExternalAccountDto dto) {
        Map<String, BigDecimal> holdings = new LinkedHashMap<>();
        for (ExternalHoldingDto h : dto.holdings()) {
            holdings.merge(h.instrument().toUpperCase(Locale.ROOT), new BigDecimal(h.amount().trim()), BigDecimal::add);
        }
        return new AccountSnapshot(
                Long.parseLong(dto.accountRef().substring("EXT-".length())),
                dto.holderAlias(),
                mapType(dto.productCode()),
                mapStatus(dto.state()),
                dto.ccy().toUpperCase(Locale.ROOT),
                holdings);
    }

    private static AccountType mapType(String productCode) {
        return switch (productCode) {
            case "CUR" -> AccountType.CURRENT;
            case "BRK" -> AccountType.BROKERAGE;
            case "CST" -> AccountType.CUSTODY;
            default -> throw new IllegalArgumentException("Unknown external product code " + productCode);
        };
    }

    private static AccountStatus mapStatus(String state) {
        return switch (state) {
            case "OPEN" -> AccountStatus.ACTIVE;
            case "BLOCKED" -> AccountStatus.FROZEN;
            case "TERMINATED" -> AccountStatus.CLOSED;
            default -> throw new IllegalArgumentException("Unknown external account state " + state);
        };
    }
}
