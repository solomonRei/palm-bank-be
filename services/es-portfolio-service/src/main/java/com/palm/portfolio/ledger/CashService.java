package com.palm.portfolio.ledger;

import com.palm.portfolio.entity.AssetEntity;
import com.palm.portfolio.entity.AssetType;
import com.palm.portfolio.entity.PositionEntity;
import com.palm.portfolio.repository.AssetRepository;
import com.palm.portfolio.repository.PositionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Cash balances, ACH holds and the amount that can leave the account. */
@Service
@RequiredArgsConstructor
public class CashService {

    private static final Set<TransactionStatus> OPEN = EnumSet.of(TransactionStatus.PENDING,
            TransactionStatus.SENT_TO_CLEARING);

    private final PositionRepository positionRepository;
    private final AssetRepository assetRepository;
    private final CashHoldRepository holdRepository;
    private final TransactionRepository transactionRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<CashBalanceResponse> balances(Long accountId) {
        return balances(accountId, clock.instant());
    }

    @Transactional(readOnly = true)
    public List<CashBalanceResponse> balances(Long accountId, Instant at) {
        Map<String, AssetEntity> cashAssets = assetRepository.findAll().stream()
                .filter(a -> a.getType() == AssetType.CASH)
                .collect(Collectors.toMap(AssetEntity::getCode, Function.identity()));
        Map<String, Builder> byCurrency = new TreeMap<>();
        for (PositionEntity p : positionRepository.findByAccountIdOrderByAssetCode(accountId)) {
            AssetEntity asset = cashAssets.get(p.getAssetCode());
            if (asset != null) {
                Builder b = byCurrency.computeIfAbsent(asset.getCurrency(), c -> new Builder());
                b.cash = b.cash.add(p.getQuantity());
            }
        }
        for (CashHoldEntity h : holdRepository.findByAccountIdAndReleaseAtAfterOrderByReleaseAt(accountId, at)) {
            byCurrency.computeIfAbsent(h.getCurrency(), c -> new Builder()).holds
                    .add(new CashBalanceResponse.Hold(h.getTransactionId(), scale(h.getAmount()), h.getReleaseAt()));
        }
        for (PortfolioTransactionEntity t : transactionRepository.findByToAccountIdAndOrderTypeAndStatusIn(
                accountId, OrderType.ACH_DEPOSIT, OPEN)) {
            Builder b = byCurrency.computeIfAbsent(currencyOf(t, cashAssets), c -> new Builder());
            b.pendingIncoming = b.pendingIncoming.add(t.getQuantity());
        }
        for (PortfolioTransactionEntity t : transactionRepository.findByFromAccountIdAndOrderTypeAndStatusIn(
                accountId, OrderType.ACH_WITHDRAWAL, OPEN)) {
            Builder b = byCurrency.computeIfAbsent(currencyOf(t, cashAssets), c -> new Builder());
            b.pendingOutgoing = b.pendingOutgoing.add(t.getQuantity());
        }
        List<CashBalanceResponse> result = new ArrayList<>();
        byCurrency.forEach((currency, b) -> result.add(b.build(currency)));
        return result;
    }

    /** Withdrawable amount for a cash balance that the caller has already locked. */
    @Transactional(readOnly = true)
    public BigDecimal withdrawable(Long accountId, String currency, BigDecimal cash, Instant at) {
        BigDecimal held = holdRepository.findByAccountIdAndReleaseAtAfterOrderByReleaseAt(accountId, at).stream()
                .filter(h -> h.getCurrency().equals(currency))
                .map(CashHoldEntity::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return cash.subtract(held).max(BigDecimal.ZERO);
    }

    private static String currencyOf(PortfolioTransactionEntity t, Map<String, AssetEntity> cashAssets) {
        AssetEntity asset = cashAssets.get(t.getAssetCode());
        return asset == null ? t.getAssetCode() : asset.getCurrency();
    }

    private static BigDecimal scale(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private static final class Builder {
        BigDecimal cash = BigDecimal.ZERO;
        BigDecimal pendingIncoming = BigDecimal.ZERO;
        BigDecimal pendingOutgoing = BigDecimal.ZERO;
        final List<CashBalanceResponse.Hold> holds = new ArrayList<>();

        CashBalanceResponse build(String currency) {
            BigDecimal held = holds.stream().map(CashBalanceResponse.Hold::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal withdrawable = cash.subtract(held).max(BigDecimal.ZERO);
            return new CashBalanceResponse(currency, scale(cash), scale(withdrawable), scale(pendingIncoming),
                    scale(pendingOutgoing), List.copyOf(holds));
        }
    }
}
