package com.palm.portfolio.ledger;

import com.palm.messaging.contract.Contracts.OrderSubmitted;
import com.palm.portfolio.entity.AssetEntity;
import com.palm.portfolio.entity.AssetType;
import com.palm.portfolio.entity.PositionEntity;
import com.palm.portfolio.entity.SettlementEntity;
import com.palm.portfolio.repository.AssetRepository;
import com.palm.portfolio.repository.PositionRepository;
import com.palm.portfolio.repository.SettlementRepository;
import com.palm.portfolio.service.PositionCreator;
import com.palm.portfolio.service.SettlementService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Executes orders from the {@code portfolio.orders} queue. A business refusal is not an exception here:
 * it is recorded as a {@code REJECTED} transaction and published, so the order owner learns why.
 */
@Slf4j
@Service
public class LedgerService {

    static final String DEFAULT_CASH = "USD";
    /** Reason on a transaction that waits for the next business window (cleared when it moves on). */
    public static final String AWAITING_BUSINESS_HOURS = "AWAITING_BUSINESS_HOURS";

    private final TransactionRepository transactions;
    private final AssetRepository assets;
    private final PositionRepository positions;
    private final SettlementRepository settlements;
    private final PositionCreator positionCreator;
    private final CashService cashService;
    private final TransactionEvents events;
    private final Clock clock;
    private final Duration clearingTime;
    private final Duration journalTime;
    private final BusinessCalendar calendar;

    public LedgerService(TransactionRepository transactions, AssetRepository assets, PositionRepository positions,
                         SettlementRepository settlements, PositionCreator positionCreator, CashService cashService,
                         TransactionEvents events, Clock clock, BusinessCalendar calendar,
                         @Value("${palm.ach.clearing-seconds:15}") long clearingSeconds,
                         @Value("${palm.journal.settlement-seconds:0}") long journalSeconds) {
        this.transactions = transactions;
        this.assets = assets;
        this.positions = positions;
        this.settlements = settlements;
        this.positionCreator = positionCreator;
        this.cashService = cashService;
        this.events = events;
        this.clock = clock;
        this.clearingTime = Duration.ofSeconds(clearingSeconds);
        this.journalTime = Duration.ofSeconds(journalSeconds);
        this.calendar = calendar;
    }

    /** Idempotent on {@code orderRef}: a repeated order returns the existing transaction untouched. */
    @Transactional
    public PortfolioTransactionEntity execute(OrderSubmitted order) {
        if (order.legs() != null && order.legs().size() > 1) {
            return executeLegs(order).get(0);
        }
        Optional<PortfolioTransactionEntity> existing = transactions.findByOrderRef(order.orderRef());
        if (existing.isPresent()) {
            log.info("Order {} already has transaction {} ({}), skipped", order.orderRef(),
                    existing.get().getId(), existing.get().getStatus());
            return existing.get();
        }
        OrderType type = OrderType.parse(order.orderType()).orElseThrow(() ->
                new AmqpRejectAndDontRequeueException("Unknown orderType " + order.orderType() + " in " + order.orderRef()));

        boolean isJournal = type == OrderType.JOURNAL_CASH || type == OrderType.JOURNAL_SECURITIES;
        PortfolioTransactionEntity tx = isJournal ? open(order, type, journalDue()) : open(order, type, null);
        switch (type) {
            case JOURNAL_CASH, JOURNAL_SECURITIES -> accept(List.of(tx));
            case ACH_DEPOSIT -> achDeposit(tx);
            case ACH_WITHDRAWAL -> achWithdrawal(tx);
        }
        return tx;
    }

    /**
     * An order of several transactions (one per asset): each leg becomes its own ledger transaction
     * ({@code legRef}), and they settle together or are all rejected - never half an order.
     * Idempotent on the leg references.
     */
    @Transactional
    public List<PortfolioTransactionEntity> executeLegs(OrderSubmitted order) {
        List<PortfolioTransactionEntity> existing = order.legs().stream()
                .map(l -> transactions.findByOrderRef(l.legRef())).flatMap(Optional::stream).toList();
        if (!existing.isEmpty()) {
            log.info("Order {} already has {} transaction(s), skipped", order.orderRef(), existing.size());
            return existing;
        }
        List<PortfolioTransactionEntity> txs = new ArrayList<>();
        Instant due = journalDue();
        for (OrderSubmitted.Leg leg : order.legs()) {
            OrderType type = OrderType.parse(leg.orderType()).filter(t -> !t.name().startsWith("ACH"))
                    .orElseThrow(() -> new AmqpRejectAndDontRequeueException("Leg " + leg.legRef()
                            + " has orderType " + leg.orderType() + "; only journals can have several transactions"));
            txs.add(open(new OrderSubmitted(order.orderId(), leg.legRef(), type.name(), order.fromAccountId(),
                    order.toAccountId(), leg.assetCode(), leg.quantity(), order.category(), null, null,
                    order.submittedAt()), type, due));
        }
        accept(txs);
        return txs;
    }

    /** When journals received now settle: after the processing time, inside the business window. */
    private Instant journalDue() {
        return calendar.completionTime(clock.instant(), journalTime);
    }

    /**
     * Journals of one order on arrival: what can be refused without positions is refused at once; the rest
     * settles now if it is due, otherwise it stays PENDING until {@link JournalSettlementService} picks it up.
     */
    private void accept(List<PortfolioTransactionEntity> txs) {
        Refusal refusal = null;
        for (PortfolioTransactionEntity tx : txs) {
            refusal = staticCheck(tx, new ArrayList<>());
            if (refusal != null) break;
        }
        if (refusal != null) {
            rejectAll(txs, refusal);
            return;
        }
        Instant due = txs.get(0).getExpectedSettlementAt();
        if (due == null || !due.isAfter(clock.instant())) {
            journal(txs);
        } else {
            log.info("Journal {} accepted, settles at {}", txs.get(0).getOrderRef(), due);
        }
    }

    /** Settles journals that came due (all transactions of one order); called by the settlement cycle. */
    void settleJournals(List<PortfolioTransactionEntity> txs) {
        journal(txs);
    }

    private PortfolioTransactionEntity open(OrderSubmitted order, OrderType type, Instant expected) {
        Instant now = clock.instant();
        PortfolioTransactionEntity tx = new PortfolioTransactionEntity();
        tx.setOrderRef(order.orderRef());
        tx.setOrderId(order.orderId());
        tx.setOrderType(type);
        tx.setStatus(TransactionStatus.PENDING);
        String asset = order.assetCode() == null || order.assetCode().isBlank()
                ? (type == OrderType.JOURNAL_SECURITIES ? "" : DEFAULT_CASH) : order.assetCode();
        tx.setAssetCode(asset);
        tx.setQuantity(order.quantity() == null ? BigDecimal.ZERO : order.quantity());
        tx.setCategory(order.category() == null || order.category().isBlank()
                ? SettlementService.DEFAULT_CATEGORY : order.category());
        tx.setBankRelationshipId(order.bankRelationshipId());
        tx.setBankLast4(order.bankLast4());
        // ACH: normalise the single account to the side the money moves on
        if (type == OrderType.ACH_DEPOSIT) {
            tx.setToAccountId(order.toAccountId() != null ? order.toAccountId() : order.fromAccountId());
        } else if (type == OrderType.ACH_WITHDRAWAL) {
            tx.setFromAccountId(order.fromAccountId() != null ? order.fromAccountId() : order.toAccountId());
        } else {
            tx.setFromAccountId(order.fromAccountId());
            tx.setToAccountId(order.toAccountId());
        }
        tx.setCreatedAt(now);
        tx.setUpdatedAt(now);
        if (expected != null && expected.isAfter(now)) {
            tx.setExpectedSettlementAt(expected);
            String wait = calendar.waitReason(now);
            if (wait != null || expected.isAfter(now.plus(journalTime))) {
                tx.setReasonCode(AWAITING_BUSINESS_HOURS);
                tx.setReason((wait != null ? wait : "Not enough time left before the cutoff (EOD); carried to the "
                        + "next business window") + ". Expected at " + expected);
            }
        }
        transactions.saveAndFlush(tx);
        events.statusChanged(tx, null);
        return tx;
    }

    // ---------------------------------------------------------------- journals

    private void journal(PortfolioTransactionEntity tx) {
        journal(List.of(tx));
    }

    /** A refusal of one transaction of a multi-asset order: what it was and why. */
    private record Refusal(PortfolioTransactionEntity tx, String code, String reason) {
    }

    /**
     * Journals of one order (one or more assets between the same two accounts). Every transaction is checked
     * first; positions change only when all of them can settle, otherwise all are rejected.
     */
    private void journal(List<PortfolioTransactionEntity> txs) {
        Refusal refusal = null;
        List<AssetEntity> found = new ArrayList<>();
        for (PortfolioTransactionEntity tx : txs) {
            refusal = staticCheck(tx, found);
            if (refusal != null) break;
        }
        if (refusal != null) {
            rejectAll(txs, refusal);
            return;
        }
        Long from = txs.get(0).getFromAccountId();
        Long to = txs.get(0).getToAccountId();
        found.forEach(a -> ensurePosition(to, a.getCode()));

        // lock order: ascending account id, then asset code - the same as POST /settlements for one asset,
        // so the paths never deadlock
        Long first = Math.min(from, to);
        Long second = Math.max(from, to);
        List<String> codes = found.stream().map(AssetEntity::getCode).sorted().toList();
        java.util.Map<String, Optional<PositionEntity>> firstLocked = new java.util.HashMap<>();
        java.util.Map<String, Optional<PositionEntity>> secondLocked = new java.util.HashMap<>();
        codes.forEach(c -> firstLocked.put(c, positions.findForUpdate(first, c)));
        codes.forEach(c -> secondLocked.put(c, positions.findForUpdate(second, c)));

        List<PositionEntity[]> moves = new ArrayList<>();
        for (int i = 0; i < txs.size() && refusal == null; i++) {
            PortfolioTransactionEntity tx = txs.get(i);
            AssetEntity asset = found.get(i);
            Optional<PositionEntity> sender = (first.equals(from) ? firstLocked : secondLocked).get(asset.getCode());
            PositionEntity receiver = (first.equals(to) ? firstLocked : secondLocked).get(asset.getCode())
                    .orElseThrow(() -> new IllegalStateException("Receiver position was not created"));
            BigDecimal available = sender.map(PositionEntity::getQuantity).orElse(BigDecimal.ZERO);
            if (available.compareTo(tx.getQuantity()) < 0) {
                refusal = new Refusal(tx, "INSUFFICIENT_FUNDS", "Account " + from + " holds "
                        + available.toPlainString() + " " + asset.getCode() + ", requested "
                        + tx.getQuantity().toPlainString());
            } else if (asset.getType() == AssetType.CASH && cashService.withdrawable(from, asset.getCurrency(),
                    available, clock.instant()).compareTo(tx.getQuantity()) < 0) {
                refusal = new Refusal(tx, "INSUFFICIENT_WITHDRAWABLE", "Only "
                        + cashService.withdrawable(from, asset.getCurrency(), available, clock.instant()).toPlainString()
                        + " " + asset.getCurrency() + " can leave account " + from + "; the rest is on deposit hold");
            } else {
                moves.add(new PositionEntity[]{sender.get(), receiver});
            }
        }
        if (refusal != null) {
            rejectAll(txs, refusal);
            return;
        }
        for (int i = 0; i < txs.size(); i++) {
            PortfolioTransactionEntity tx = txs.get(i);
            PositionEntity sender = moves.get(i)[0];
            PositionEntity receiver = moves.get(i)[1];
            sender.debit(tx.getQuantity());
            receiver.credit(tx.getQuantity());
            recordSettlement(tx, sender.getQuantity(), receiver.getQuantity());
            move(tx, TransactionStatus.SETTLED, null, null);
            log.info("Journal {} settled: {} {} {} -> {}", tx.getOrderRef(), tx.getQuantity().toPlainString(),
                    tx.getAssetCode(), from, to);
        }
    }

    /** Checks that need no positions; on success the asset is appended to {@code found}. */
    private Refusal staticCheck(PortfolioTransactionEntity tx, List<AssetEntity> found) {
        Long from = tx.getFromAccountId();
        Long to = tx.getToAccountId();
        if (from == null || to == null || from.equals(to)) {
            return new Refusal(tx, "INVALID_ORDER", "A journal needs two different accounts");
        }
        Optional<AssetEntity> asset = assets.findById(tx.getAssetCode());
        if (asset.isEmpty()) {
            return new Refusal(tx, "ASSET_NOT_FOUND", "Asset " + tx.getAssetCode() + " not found");
        }
        AssetEntity a = asset.get();
        if (tx.getQuantity().signum() <= 0) {
            return new Refusal(tx, "INVALID_ORDER", "quantity must be positive");
        }
        if (tx.getQuantity().stripTrailingZeros().scale() > a.getQuantityScale()) {
            return new Refusal(tx, "INVALID_ORDER", "Asset " + a.getCode() + " allows at most "
                    + a.getQuantityScale() + " decimal places");
        }
        if ((tx.getOrderType() == OrderType.JOURNAL_CASH) != (a.getType() == AssetType.CASH)) {
            return new Refusal(tx, "INVALID_ORDER", tx.getOrderType() + " cannot move " + a.getType() + " " + a.getCode());
        }
        if (!a.isTransferable()) {
            return new Refusal(tx, "ASSET_NOT_TRANSFERABLE", "Asset " + a.getCode() + " is " + a.getStatus());
        }
        found.add(a);
        return null;
    }

    /** The refused transaction gets its own reason; the others of the order say which one stopped them. */
    private void rejectAll(List<PortfolioTransactionEntity> txs, Refusal refusal) {
        for (PortfolioTransactionEntity tx : txs) {
            if (tx == refusal.tx()) {
                reject(tx, refusal.code(), refusal.reason());
            } else {
                reject(tx, refusal.code(), "Not executed: transaction " + refusal.tx().getOrderRef() + " ("
                        + refusal.tx().getAssetCode() + ") of the same order was refused - " + refusal.reason());
            }
        }
    }

    /** Keeps {@code GET /settlements/{ref}} working for journals that came through the queue. */
    private void recordSettlement(PortfolioTransactionEntity tx, BigDecimal fromAfter, BigDecimal toAfter) {
        if (settlements.findByTransferRef(tx.getOrderRef()).isPresent()) {
            return;
        }
        SettlementEntity s = new SettlementEntity();
        s.setTransferRef(tx.getOrderRef());
        s.setFromAccountId(tx.getFromAccountId());
        s.setToAccountId(tx.getToAccountId());
        s.setAssetCode(tx.getAssetCode());
        s.setQuantity(tx.getQuantity());
        s.setCategory(tx.getCategory());
        s.setFromBalanceAfter(fromAfter);
        s.setToBalanceAfter(toAfter);
        s.setSettledAt(clock.instant());
        settlements.save(s);
    }

    // ---------------------------------------------------------------- ACH

    private void achDeposit(PortfolioTransactionEntity tx) {
        Optional<AssetEntity> cash = achCash(tx);
        if (cash.isEmpty() || !validAmount(tx, cash.get())) {
            return;
        }
        sendToClearing(tx);
    }

    /** The money leaves the cash balance now (reserved); a returned withdrawal gives it back. */
    private void achWithdrawal(PortfolioTransactionEntity tx) {
        Optional<AssetEntity> cash = achCash(tx);
        if (cash.isEmpty() || !validAmount(tx, cash.get())) {
            return;
        }
        Long account = tx.getFromAccountId();
        Optional<PositionEntity> position = positions.findForUpdate(account, cash.get().getCode());
        BigDecimal balance = position.map(PositionEntity::getQuantity).orElse(BigDecimal.ZERO);
        BigDecimal withdrawable = cashService.withdrawable(account, cash.get().getCurrency(), balance, clock.instant());
        if (position.isEmpty() || withdrawable.compareTo(tx.getQuantity()) < 0) {
            reject(tx, "INSUFFICIENT_WITHDRAWABLE", "Withdrawable " + withdrawable.toPlainString() + " "
                    + cash.get().getCurrency() + " (cash " + balance.toPlainString() + " minus deposit holds), requested "
                    + tx.getQuantity().toPlainString());
            return;
        }
        position.get().debit(tx.getQuantity());
        sendToClearing(tx);
    }

    private Optional<AssetEntity> achCash(PortfolioTransactionEntity tx) {
        if (tx.achAccountId() == null) {
            reject(tx, "INVALID_ORDER", "ACH order without an account");
            return Optional.empty();
        }
        Optional<AssetEntity> asset = assets.findById(tx.getAssetCode()).filter(a -> a.getType() == AssetType.CASH);
        if (asset.isEmpty()) {
            reject(tx, "INVALID_ORDER", "ACH moves cash only, " + tx.getAssetCode() + " is not a cash asset");
        }
        return asset;
    }

    private void sendToClearing(PortfolioTransactionEntity tx) {
        Instant now = clock.instant();
        Instant due = calendar.completionTime(now, clearingTime);
        tx.setExpectedSettlementAt(due);
        String wait = due.isAfter(now.plus(clearingTime)) ? (calendar.waitReason(now) != null ? calendar.waitReason(now)
                : "Clearing cannot finish before the cutoff (EOD); carried to the next business window")
                + ". Expected at " + due : null;
        move(tx, TransactionStatus.SENT_TO_CLEARING, wait == null ? null : AWAITING_BUSINESS_HOURS, wait);
        log.info("{} {} sent to ACH clearing, expected {}", tx.getOrderType(), tx.getOrderRef(),
                tx.getExpectedSettlementAt());
    }

    // ---------------------------------------------------------------- helpers

    private boolean validAmount(PortfolioTransactionEntity tx, AssetEntity asset) {
        if (tx.getQuantity().signum() <= 0) {
            reject(tx, "INVALID_ORDER", "quantity must be positive");
            return false;
        }
        if (tx.getQuantity().stripTrailingZeros().scale() > asset.getQuantityScale()) {
            reject(tx, "INVALID_ORDER", "Asset " + asset.getCode() + " allows at most "
                    + asset.getQuantityScale() + " decimal places");
            return false;
        }
        return true;
    }

    private void ensurePosition(Long accountId, String assetCode) {
        try {
            positionCreator.ensureExists(accountId, assetCode);
        } catch (DataIntegrityViolationException createdConcurrently) {
            // created by a concurrent transaction: it exists now
        }
    }

    private void reject(PortfolioTransactionEntity tx, String code, String reason) {
        move(tx, TransactionStatus.REJECTED, code, reason);
        log.info("Order {} rejected: {} {}", tx.getOrderRef(), code, reason);
    }

    void move(PortfolioTransactionEntity tx, TransactionStatus target, String code, String reason) {
        TransactionStatus previous = tx.moveTo(target, clock.instant(), code, reason);
        transactions.saveAndFlush(tx);
        events.statusChanged(tx, previous);
    }
}
