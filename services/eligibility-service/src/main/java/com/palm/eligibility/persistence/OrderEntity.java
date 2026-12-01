package com.palm.eligibility.persistence;

import com.palm.domain.order.OrderStatus;
import com.palm.domain.order.OrderType;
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

/**
 * A client order: a journal between two accounts or an ACH transfer with a linked bank account.
 * The status follows {@link OrderStatus}; every change goes through {@link #moveTo} so the state
 * machine is enforced in one place.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "transfer_order")
public class OrderEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    private OrderType orderType;
    /** Business reference used on the bus and by EsPortfolio for idempotency: ORD-{id}. */
    private String orderRef;
    private Long fromAccountId;
    private Long toAccountId;
    private String assetCode;
    @Column(precision = 19, scale = 4)
    private BigDecimal quantity;
    @Enumerated(EnumType.STRING)
    private OrderStatus status;
    private String createdBy;
    /** Real user when the order was created while impersonating {@link #createdBy}. */
    private String impersonatedBy;
    private Instant createdAt;
    private Instant updatedAt;

    // ---- eligibility
    private String lastDecision;
    private Instant lastCheckedAt;
    private String rulesVersion;
    /** Last eligibility result as JSON (reasons, conditions, warnings) - shown back to the client. */
    @Column(columnDefinition = "TEXT")
    private String lastResult;
    private String category;
    /** Owner credited with an IRA contribution (for the per-person annual limit). */
    private Long beneficiaryPartyId;
    private Long authorizationId;
    private String authorizationType;
    private boolean loaConsumed;
    private boolean approvalRequired;
    private String approvedBy;
    private String approvedByImpersonator;
    private Instant approvedAt;

    // ---- ACH
    private Long bankRelationshipId;
    private String bankLast4;
    private Integer iraTaxYear;

    // ---- execution (queue)
    /** Idempotency-Key of the submission. */
    private String executionKey;
    private Instant submittedAt;
    private Instant completedAt;
    /** Kept for v2 rows that were settled synchronously. */
    private Instant executedAt;
    private Long settlementId;
    private Long transactionId;
    private String transactionStatus;
    private String reasonCode;
    private String reason;
    /** When EsPortfolio expects the transaction(s) to settle; null once settled or refused. */
    private Instant expectedSettlementAt;

    @Version
    private long version;

    /** Enforced status change; returns the previous status. */
    public OrderStatus moveTo(OrderStatus target, Instant at) {
        OrderStatus previous = status;
        previous.assertCanTransitionTo(target);
        status = target;
        updatedAt = at;
        return previous;
    }

    /** The brokerage account an ACH order belongs to. */
    public Long achAccountId() {
        return orderType == OrderType.ACH_DEPOSIT ? toAccountId : fromAccountId;
    }

    public boolean isApproved() {
        return approvedAt != null;
    }
}
