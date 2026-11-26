package com.palm.portfolio.service;

import com.palm.portfolio.entity.AssetEntity;
import com.palm.portfolio.entity.PositionEntity;
import com.palm.portfolio.entity.SettlementEntity;
import com.palm.portfolio.repository.AssetRepository;
import com.palm.portfolio.repository.PositionRepository;
import com.palm.portfolio.repository.SettlementRepository;
import com.palm.portfolio.web.dto.SettlementReceipt;
import com.palm.portfolio.web.dto.SettlementRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The only operation that changes positions. Runs in one transaction; positions are locked in ascending
 * account id order so two opposite settlements can never deadlock. {@code transferRef} makes it idempotent.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SettlementService {

    public static final String DEFAULT_CATEGORY = "STANDARD";

    private final AssetRepository assetRepository;
    private final PositionRepository positionRepository;
    private final SettlementRepository settlementRepository;
    private final PositionCreator positionCreator;
    private final Clock clock;

    @Transactional
    public SettlementReceipt settle(SettlementRequest request) {
        if (request.fromAccountId().equals(request.toAccountId())) {
            throw PortfolioException.badRequest("fromAccountId and toAccountId must differ");
        }
        if (request.quantity().signum() <= 0) {
            throw PortfolioException.badRequest("quantity must be positive");
        }
        Optional<SettlementReceipt> replay = findReplay(request);
        if (replay.isPresent()) {
            return replay.get();
        }

        AssetEntity asset = assetRepository.findById(request.assetCode())
                .orElseThrow(() -> PortfolioException.assetNotFound(request.assetCode()));
        if (!asset.isTransferable()) {
            throw new PortfolioException(HttpStatus.CONFLICT, "ASSET_NOT_TRANSFERABLE",
                    "Asset " + asset.getCode() + " is " + asset.getStatus() + " and cannot be settled");
        }
        requireScale(asset, request.quantity());

        try {
            positionCreator.ensureExists(request.toAccountId(), asset.getCode());
        } catch (DataIntegrityViolationException createdConcurrently) {
            // the receiver position was created by a concurrent settlement: fine, it exists now
        }

        // lock order: ascending account id (deadlock-free for opposite transfers)
        Long first = Math.min(request.fromAccountId(), request.toAccountId());
        Long second = Math.max(request.fromAccountId(), request.toAccountId());
        Optional<PositionEntity> lockedFirst = positionRepository.findForUpdate(first, asset.getCode());
        Optional<PositionEntity> lockedSecond = positionRepository.findForUpdate(second, asset.getCode());
        Optional<PositionEntity> sender = first.equals(request.fromAccountId()) ? lockedFirst : lockedSecond;
        PositionEntity receiver = (first.equals(request.toAccountId()) ? lockedFirst : lockedSecond)
                .orElseThrow(() -> new IllegalStateException("Receiver position was not created"));

        // a concurrent request with the same ref may have committed while we waited for the locks
        replay = findReplay(request);
        if (replay.isPresent()) {
            return replay.get();
        }

        if (sender.isEmpty() || !sender.get().covers(request.quantity())) {
            BigDecimal available = sender.map(PositionEntity::getQuantity).orElse(BigDecimal.ZERO);
            throw new PortfolioException(HttpStatus.CONFLICT, "INSUFFICIENT_FUNDS",
                    "Account " + request.fromAccountId() + " holds " + available.toPlainString() + " "
                            + asset.getCode() + ", requested " + request.quantity().toPlainString());
        }
        sender.get().debit(request.quantity());
        receiver.credit(request.quantity());

        SettlementEntity settlement = new SettlementEntity();
        settlement.setTransferRef(request.transferRef());
        settlement.setFromAccountId(request.fromAccountId());
        settlement.setToAccountId(request.toAccountId());
        settlement.setAssetCode(asset.getCode());
        settlement.setQuantity(request.quantity());
        settlement.setCategory(categoryOf(request));
        settlement.setFromBalanceAfter(sender.get().getQuantity());
        settlement.setToBalanceAfter(receiver.getQuantity());
        settlement.setSettledAt(clock.instant());
        settlementRepository.saveAndFlush(settlement);
        log.info("Settled {}: {} {} from {} to {}", request.transferRef(), request.quantity().toPlainString(),
                asset.getCode(), request.fromAccountId(), request.toAccountId());
        return SettlementReceipt.of(settlement, false);
    }

    /** Called after a unique-constraint race on transferRef: the winner's settlement is the answer. */
    @Transactional(readOnly = true)
    public SettlementReceipt replayAfterRace(SettlementRequest request) {
        return findReplay(request).orElseThrow(() ->
                new PortfolioException(HttpStatus.CONFLICT, "CONCURRENT_MODIFICATION",
                        "Settlement " + request.transferRef() + " is being processed concurrently, retry"));
    }

    @Transactional(readOnly = true)
    public SettlementReceipt get(String transferRef) {
        return settlementRepository.findByTransferRef(transferRef)
                .map(s -> SettlementReceipt.of(s, false))
                .orElseThrow(() -> new PortfolioException(HttpStatus.NOT_FOUND, "SETTLEMENT_NOT_FOUND",
                        "Settlement " + transferRef + " not found"));
    }

    @Transactional(readOnly = true)
    public List<SettlementReceipt> findByAccount(Long accountId, Instant since) {
        return settlementRepository.findByAccountSince(accountId, since == null ? Instant.EPOCH : since).stream()
                .map(s -> SettlementReceipt.of(s, false))
                .toList();
    }

    private Optional<SettlementReceipt> findReplay(SettlementRequest request) {
        return settlementRepository.findByTransferRef(request.transferRef()).map(existing -> {
            if (!sameParameters(existing, request)) {
                throw new PortfolioException(HttpStatus.CONFLICT, "SETTLEMENT_CONFLICT",
                        "Settlement " + request.transferRef() + " already exists with different parameters");
            }
            return SettlementReceipt.of(existing, true);
        });
    }

    private static boolean sameParameters(SettlementEntity s, SettlementRequest r) {
        return s.getFromAccountId().equals(r.fromAccountId())
                && s.getToAccountId().equals(r.toAccountId())
                && s.getAssetCode().equals(r.assetCode())
                && s.getQuantity().compareTo(r.quantity()) == 0
                && Objects.equals(s.getCategory(), categoryOf(r));
    }

    private static String categoryOf(SettlementRequest r) {
        return r.category() == null || r.category().isBlank() ? DEFAULT_CATEGORY : r.category();
    }

    static void requireScale(AssetEntity asset, BigDecimal quantity) {
        if (quantity.stripTrailingZeros().scale() > asset.getQuantityScale()) {
            throw PortfolioException.badRequest("Asset " + asset.getCode() + " allows at most "
                    + asset.getQuantityScale() + " decimal places");
        }
    }
}
