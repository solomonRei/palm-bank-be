package com.palm.portfolio.ledger;

import com.palm.portfolio.entity.AssetEntity;
import com.palm.portfolio.entity.PositionEntity;
import com.palm.portfolio.repository.AssetRepository;
import com.palm.portfolio.repository.PositionRepository;
import com.palm.portfolio.service.PositionCreator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Simulated NACHA clearing. Transactions {@code SENT_TO_CLEARING} whose {@code expectedSettlementAt} has come
 * are settled or returned (magic cents, see {@link AchReturnCode}); each one in its own database transaction.
 */
@Slf4j
@Service
public class AchClearingService {

    private final TransactionRepository transactions;
    private final PositionRepository positions;
    private final AssetRepository assets;
    private final PositionCreator positionCreator;
    private final CashHoldRepository holds;
    private final TransactionEvents events;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final Duration depositHold;

    public AchClearingService(TransactionRepository transactions, PositionRepository positions, AssetRepository assets,
                              PositionCreator positionCreator, CashHoldRepository holds, TransactionEvents events,
                              TransactionTemplate tx, Clock clock,
                              @Value("${palm.ach.deposit-hold-seconds:120}") long depositHoldSeconds) {
        this.transactions = transactions;
        this.positions = positions;
        this.assets = assets;
        this.positionCreator = positionCreator;
        this.holds = holds;
        this.events = events;
        this.tx = tx;
        this.clock = clock;
        this.depositHold = Duration.ofSeconds(depositHoldSeconds);
    }

    /** One clearing cycle "as of" {@code now} (tests pass their own instant). Returns how many were cleared. */
    public int clearDue(Instant now) {
        List<Long> due = transactions.findDue(TransactionStatus.SENT_TO_CLEARING, now);
        int cleared = 0;
        for (Long id : due) {
            try {
                Boolean done = tx.execute(status -> clearOne(id, now));
                if (Boolean.TRUE.equals(done)) {
                    cleared++;
                }
            } catch (RuntimeException e) {
                log.error("ACH clearing of transaction {} failed, will retry next cycle", id, e);
            }
        }
        return cleared;
    }

    public int clearDueNow() {
        return clearDue(clock.instant());
    }

    private boolean clearOne(Long id, Instant now) {
        PortfolioTransactionEntity t = transactions.findForUpdate(id).orElse(null);
        if (t == null || t.getStatus() != TransactionStatus.SENT_TO_CLEARING) {
            return false; // another instance got it first
        }
        Optional<AchReturnCode> returned = AchReturnCode.forAmount(t.getQuantity());
        AssetEntity cash = assets.findById(t.getAssetCode()).orElseThrow();
        Long account = t.achAccountId();
        if (t.getOrderType() == OrderType.ACH_DEPOSIT) {
            if (returned.isPresent()) {
                move(t, TransactionStatus.RETURNED, returned.get(), now);
            } else {
                cashPosition(account, cash.getCode()).credit(t.getQuantity());
                holds.save(new CashHoldEntity(t.getId(), account, cash.getCurrency(),
                        t.getQuantity(), now.plus(depositHold), now));
                move(t, TransactionStatus.SETTLED, null, now);
            }
        } else {
            if (returned.isPresent()) {
                cashPosition(account, cash.getCode()).credit(t.getQuantity()); // the reserved money comes back
                move(t, TransactionStatus.RETURNED, returned.get(), now);
            } else {
                move(t, TransactionStatus.SETTLED, null, now);
            }
        }
        log.info("ACH {} {} -> {}", t.getOrderType(), t.getOrderRef(), t.getStatus());
        return true;
    }

    private PositionEntity cashPosition(Long account, String code) {
        try {
            positionCreator.ensureExists(account, code);
        } catch (DataIntegrityViolationException createdConcurrently) {
            // exists now
        }
        return positions.findForUpdate(account, code).orElseThrow();
    }

    private void move(PortfolioTransactionEntity t, TransactionStatus target, AchReturnCode code, Instant now) {
        TransactionStatus previous = t.moveTo(target, now, code == null ? null : code.name(),
                code == null ? null : code.description());
        transactions.saveAndFlush(t);
        events.statusChanged(t, previous);
    }
}
