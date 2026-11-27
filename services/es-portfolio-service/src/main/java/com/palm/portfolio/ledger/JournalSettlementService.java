package com.palm.portfolio.ledger;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Settles journals whose time has come: after the processing time and inside the business window
 * ({@link BusinessCalendar}). All transactions of one order settle together, each order in its own database
 * transaction; balances are checked again at this point, so a sender who spent the money meanwhile is refused.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class JournalSettlementService {

    private final TransactionRepository transactions;
    private final LedgerService ledger;
    private final TransactionTemplate tx;
    private final Clock clock;

    /** One cycle "as of" {@code now} (tests pass their own instant). Returns how many orders were handled. */
    public int settleDue(Instant now) {
        Set<Long> orders = new LinkedHashSet<>();
        for (Long id : transactions.findDueJournals(now)) {
            transactions.findById(id).ifPresent(t -> orders.add(t.getOrderId() != null ? t.getOrderId() : -t.getId()));
        }
        int handled = 0;
        for (Long order : orders) {
            try {
                Boolean done = tx.execute(status -> settleOrder(order));
                if (Boolean.TRUE.equals(done)) {
                    handled++;
                }
            } catch (RuntimeException e) {
                log.error("Settlement of journal order {} failed, will retry next cycle", order, e);
            }
        }
        return handled;
    }

    public int settleDueNow() {
        return settleDue(clock.instant());
    }

    private boolean settleOrder(Long key) {
        List<PortfolioTransactionEntity> pending = key < 0
                ? transactions.findById(-key).stream().toList()
                : transactions.findByOrderIdAndStatus(key, TransactionStatus.PENDING);
        List<PortfolioTransactionEntity> locked = pending.stream()
                .map(t -> transactions.findForUpdate(t.getId()).orElse(null))
                .filter(t -> t != null && t.getStatus() == TransactionStatus.PENDING)
                .toList();
        if (locked.isEmpty()) {
            return false; // another instance got it first
        }
        ledger.settleJournals(locked);
        return true;
    }
}
