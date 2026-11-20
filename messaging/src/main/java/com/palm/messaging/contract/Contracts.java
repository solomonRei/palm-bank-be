package com.palm.messaging.contract;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Message payloads exchanged between services (the wire contract; see docs/messaging.md).
 * Enum-like fields are plain strings so a producer can add a value without breaking old consumers.
 */
public final class Contracts {

    private Contracts() {
    }

    /** Command EligibilityService -> EsPortfolio: execute an approved, eligible order. */
    public record OrderSubmitted(Long orderId,
                                 String orderRef,
                                 String orderType,          // JOURNAL_CASH | JOURNAL_SECURITIES | ACH_DEPOSIT | ACH_WITHDRAWAL
                                 Long fromAccountId,        // null for ACH_DEPOSIT
                                 Long toAccountId,          // null for ACH_WITHDRAWAL
                                 String assetCode,
                                 BigDecimal quantity,
                                 String category,           // STANDARD | IRA_CONTRIBUTION | IRA_DISTRIBUTION | ...
                                 Long bankRelationshipId,   // ACH only
                                 String bankLast4,          // ACH only, for statements and alerts
                                 Instant submittedAt,
                                 List<Leg> legs) {          // journals with several assets; null = one transaction
        public static final String TYPE = "OrderSubmitted";

        /** Order with a single transaction (assetCode / quantity above). */
        public OrderSubmitted(Long orderId, String orderRef, String orderType, Long fromAccountId, Long toAccountId,
                              String assetCode, BigDecimal quantity, String category, Long bankRelationshipId,
                              String bankLast4, Instant submittedAt) {
            this(orderId, orderRef, orderType, fromAccountId, toAccountId, assetCode, quantity, category,
                    bankRelationshipId, bankLast4, submittedAt, null);
        }

        /**
         * One transaction of a multi-asset journal. All legs of an order settle together or not at all;
         * each becomes its own ledger transaction identified by {@code legRef} (e.g. ORD-61-2).
         */
        public record Leg(String legRef, String orderType, String assetCode, BigDecimal quantity) {
        }
    }

    /** Event EsPortfolio -> *: a ledger transaction changed status. */
    public record TransactionStatusChanged(Long transactionId,
                                           Long orderId,
                                           String orderRef,
                                           String orderType,
                                           String status,           // TransactionStatus
                                           String previousStatus,
                                           Long fromAccountId,
                                           Long toAccountId,
                                           String assetCode,
                                           BigDecimal quantity,
                                           String reasonCode,       // e.g. INSUFFICIENT_FUNDS, R01
                                           String reason,
                                           Instant expectedSettlementAt,
                                           Instant occurredAt) {
        public static final String TYPE = "TransactionStatusChanged";
    }

    /** Event EligibilityService -> *: an order changed status. */
    public record OrderStatusChanged(Long orderId,
                                     String orderRef,
                                     String orderType,
                                     String status,              // OrderStatus
                                     String previousStatus,
                                     Long fromAccountId,
                                     Long toAccountId,
                                     String assetCode,
                                     BigDecimal quantity,
                                     String createdBy,
                                     String reasonCode,
                                     String reason,
                                     Instant occurredAt) {
        public static final String TYPE = "OrderStatusChanged";
    }

    /** Event EsPortfolio -> *: drift of an account against its model portfolio after a change. */
    public record RebalanceEvaluated(Long accountId,
                                     Long modelPortfolioId,
                                     String modelName,
                                     boolean rebalanceRequired,
                                     BigDecimal maxAbsoluteDriftPp,
                                     List<Drift> drifts,
                                     List<ProposedTrade> proposal,
                                     String trigger,             // e.g. ORD-15
                                     Instant evaluatedAt) {
        public static final String TYPE = "RebalanceEvaluated";

        public record Drift(String assetCode, BigDecimal targetPct, BigDecimal actualPct, BigDecimal driftPp,
                            boolean outsideBand) {
        }

        public record ProposedTrade(String side, String assetCode, BigDecimal quantity, BigDecimal notional) {
        }
    }

    /** Event IAM -> *: bank (ACH) relationship created, verified, rejected or removed. */
    public record BankRelationshipChanged(Long relationshipId, Long accountId, String status, String previousStatus,
                                          String bankName, String accountLast4, String nickname, Instant occurredAt) {
        public static final String TYPE = "BankRelationshipChanged";
    }

    /** Event IAM -> *: contact or notification details of a party changed (security alert). */
    public record ProfileChanged(Long partyId, List<String> changedFields, Instant occurredAt) {
        public static final String TYPE = "ProfileChanged";
    }

    /** Event IAM -> *: money-movement configuration of an account changed. */
    public record AccountConfigurationChanged(Long accountId, List<String> changedFields, String changedBy,
                                              Instant occurredAt) {
        public static final String TYPE = "AccountConfigurationChanged";
    }
}
