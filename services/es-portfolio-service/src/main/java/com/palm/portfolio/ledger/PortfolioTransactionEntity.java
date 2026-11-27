package com.palm.portfolio.ledger;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/** A movement in the books for one order (unique {@code orderRef}). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "portfolio_transaction")
public class PortfolioTransactionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64, unique = true)
    private String orderRef;

    private Long orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private OrderType orderType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private TransactionStatus status;

    private Long fromAccountId;

    private Long toAccountId;

    @Column(nullable = false, length = 32)
    private String assetCode;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    @Column(length = 32)
    private String category;

    private Long bankRelationshipId;

    @Column(length = 4)
    private String bankLast4;

    @Column(length = 48)
    private String reasonCode;

    @Column(length = 500)
    private String reason;

    private Instant expectedSettlementAt;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    private Instant settledAt;

    @Version
    private long version;

    /**
     * Moves to {@code target} if the transition table allows it.
     *
     * @return the previous status
     */
    public TransactionStatus moveTo(TransactionStatus target, Instant at, String reasonCode, String reason) {
        if (!status.canMoveTo(target)) {
            throw new IllegalStateException("Transaction " + orderRef + ": " + status + " -> " + target + " is not allowed");
        }
        TransactionStatus previous = status;
        status = target;
        updatedAt = at;
        if (reasonCode != null) {
            this.reasonCode = reasonCode;
            this.reason = reason;
        } else if (LedgerService.AWAITING_BUSINESS_HOURS.equals(this.reasonCode)) {
            // the wait is over
            this.reasonCode = null;
            this.reason = null;
        }
        if (target == TransactionStatus.SETTLED) {
            settledAt = at;
        }
        return previous;
    }

    /** The account whose cash an ACH order moves. */
    public Long achAccountId() {
        return orderType == OrderType.ACH_DEPOSIT ? toAccountId : fromAccountId;
    }
}
