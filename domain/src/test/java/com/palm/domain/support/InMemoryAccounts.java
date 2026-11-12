package com.palm.domain.support;

import com.palm.domain.model.AccountStatus;
import com.palm.domain.model.AccountType;
import com.palm.domain.model.Asset;
import com.palm.domain.model.AssetStatus;
import com.palm.domain.model.AssetType;
import com.palm.domain.port.AccountDataPort;
import com.palm.domain.port.AccountSnapshot;
import com.palm.domain.port.AssetCatalog;
import com.palm.domain.port.TransferHistoryPort;
import com.palm.domain.model.TransferRequest;

import java.time.Instant;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Test doubles for the domain ports. */
public class InMemoryAccounts implements AccountDataPort, AssetCatalog, TransferHistoryPort {

    public static final Asset USD = new Asset("USD", AssetType.CASH, "USD", "USD", 2, AssetStatus.ACTIVE);
    public static final Asset EUR = new Asset("EUR", AssetType.CASH, "EUR", "EUR", 2, AssetStatus.ACTIVE);
    public static final Asset ACME = new Asset("EDU-ACME", AssetType.SECURITY, "Acme", "USD", 0, AssetStatus.ACTIVE);
    public static final Asset HALT = new Asset("EDU-HALT", AssetType.SECURITY, "Halted", "USD", 0, AssetStatus.SUSPENDED);

    /** History stub: amount already sent today, and an id returned as a recent duplicate. */
    public BigDecimal executedToday = BigDecimal.ZERO;
    public Long duplicateId;
    public Instant lastHistorySince;

    private final Map<Long, AccountSnapshot> accounts = new HashMap<>();
    private final Map<String, Asset> assets = new HashMap<>(Map.of("USD", USD, "EUR", EUR, "EDU-ACME", ACME, "EDU-HALT", HALT));

    public InMemoryAccounts add(long id, AccountType type, AccountStatus status, String ccy, Map<String, String> holdings) {
        Map<String, BigDecimal> h = new HashMap<>();
        holdings.forEach((k, v) -> h.put(k, new BigDecimal(v)));
        accounts.put(id, new AccountSnapshot(id, "Client-" + id, type, status, ccy, h));
        return this;
    }

    /** Standard fixture: 1 = CURRENT USD 700, 2 = CURRENT USD empty, 3 = BROKERAGE 5000 USD + 120 ACME,
     *  4 = BROKERAGE empty, 5 = CURRENT EUR, 6 = CLOSED, 7 = CUSTODY, 8 = FROZEN brokerage. */
    public static InMemoryAccounts standard() {
        return new InMemoryAccounts()
                .add(1, AccountType.CURRENT, AccountStatus.ACTIVE, "USD", Map.of("USD", "700.00"))
                .add(2, AccountType.CURRENT, AccountStatus.ACTIVE, "USD", Map.of())
                .add(3, AccountType.BROKERAGE, AccountStatus.ACTIVE, "USD", Map.of("USD", "5000", "EDU-ACME", "120"))
                .add(4, AccountType.BROKERAGE, AccountStatus.ACTIVE, "USD", Map.of())
                .add(5, AccountType.CURRENT, AccountStatus.ACTIVE, "EUR", Map.of("EUR", "900"))
                .add(6, AccountType.CURRENT, AccountStatus.CLOSED, "USD", Map.of("USD", "50"))
                .add(7, AccountType.CUSTODY, AccountStatus.ACTIVE, "USD", Map.of())
                .add(8, AccountType.BROKERAGE, AccountStatus.FROZEN, "USD", Map.of("USD", "1000", "EDU-HALT", "5"));
    }

    @Override
    public Optional<AccountSnapshot> findAccount(Long accountId) {
        return Optional.ofNullable(accounts.get(accountId));
    }

    @Override
    public String sourceName() {
        return "in-memory";
    }

    @Override
    public Optional<Asset> findByCode(String code) {
        return Optional.ofNullable(assets.get(code));
    }

    @Override
    public BigDecimal executedOutgoingSince(Long accountId, String assetCode, Instant since) {
        lastHistorySince = since;
        return executedToday;
    }

    @Override
    public Optional<Long> findExecutedDuplicate(TransferRequest request, Instant since) {
        return Optional.ofNullable(duplicateId);
    }
}
