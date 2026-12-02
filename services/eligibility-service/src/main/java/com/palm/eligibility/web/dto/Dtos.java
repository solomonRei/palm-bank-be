package com.palm.eligibility.web.dto;

import com.palm.domain.ach.AchDirection;
import com.palm.domain.policy.PolicyScope;
import com.palm.eligibility.service.EligibilityView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class Dtos {

    private Dtos() {
    }

    // ---------------------------------------------------------------- requests

    /** Journal between two accounts (JNLC / JNLS by asset type). */
    /**
     * Either one asset ({@code assetCode} + {@code quantity}) or several {@code legs}: one order, one transaction
     * per asset, settled together.
     */
    public record CreateTransferRequest(@NotNull Long fromAccountId,
                                        @NotNull Long toAccountId,
                                        @Size(max = 32) String assetCode,
                                        @Positive @Digits(integer = 15, fraction = 4) BigDecimal quantity,
                                        @Size(max = 64) String createdBy,
                                        @Valid @Size(max = 20) List<LegRequest> legs) {

        public CreateTransferRequest(Long fromAccountId, Long toAccountId, String assetCode, BigDecimal quantity,
                                     String createdBy) {
            this(fromAccountId, toAccountId, assetCode, quantity, createdBy, null);
        }

        /** The requested transactions: {@code legs}, or the single asset when no legs are given. */
        public List<LegRequest> lines() {
            if (legs != null && !legs.isEmpty()) {
                return legs;
            }
            return assetCode == null || quantity == null ? List.of() : List.of(new LegRequest(assetCode, quantity));
        }
    }

    public record LegRequest(@NotBlank @Size(max = 32) String assetCode,
                             @NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal quantity) {
    }

    /** ACH with a linked bank account: INCOMING = deposit, OUTGOING = withdrawal. */
    public record CreateAchTransferRequest(@NotNull Long accountId,
                                           @NotNull Long bankRelationshipId,
                                           @NotNull AchDirection direction,
                                           @NotNull @Positive @Digits(integer = 13, fraction = 2) BigDecimal amount,
                                           @Size(max = 64) String createdBy,
                                           @Min(2000) @Max(2100) Integer iraTaxYear) {
    }

    /** approvedBy is a fallback for callers that send no X-User header. */
    public record ApprovalRequest(@Size(max = 64) String approvedBy) {
    }

    public record CancelRequest(@Size(max = 64) String canceledBy) {
    }

    public record PolicyPutRequest(@NotNull PolicyScope scope,
                                   @Size(max = 32) String scopeValue,
                                   @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal value,
                                   @Size(max = 64) String updatedBy) {
    }

    // ---------------------------------------------------------------- views

    public record StatusChange(String from, String to, String source, String note, Instant at) {
    }

    public record HistoryItem(String action, String description, Instant occurredAt) {
    }

    public record OrderView(Long id, String orderRef, String orderType,
                            Long fromAccountId, Long toAccountId, String assetCode, BigDecimal quantity,
                            String status, String createdBy, Instant createdAt, Instant updatedAt, String category,
                            Long bankRelationshipId, String bankLast4, Integer iraTaxYear,
                            boolean approvalRequired, String approvedBy, Instant approvedAt,
                            Instant submittedAt, Instant completedAt,
                            Long transactionId, String transactionStatus, String reasonCode, String reason,
                            Instant expectedSettlementAt,
                            List<String> allowedNextStatuses, EligibilityView lastEligibility,
                            List<StatusChange> statusHistory, List<HistoryItem> audit,
                            String impersonatedBy, String approvedByImpersonator,
                            List<DocumentOverrideView> documentOverrides,
                            List<LegView> legs) {
    }

    /** One transaction of an order with its own eligibility result and ledger status. */
    public record LegView(int legNo, String legRef, String orderType, String assetCode, BigDecimal quantity,
                          String decision, EligibilityView eligibility, Long transactionId,
                          String transactionStatus, String reasonCode, String reason) {
    }

    /** Active Home Office override of one DOCUMENT condition of the order. */
    public record DocumentOverrideView(Long id, String conditionCode, String reason, String grantedBy,
                                       String impersonatedBy, Instant grantedAt) {
    }

    public record DocumentOverrideRequest(@NotBlank @Size(max = 64) String conditionCode,
                                          @NotBlank @Size(max = 500) String reason,
                                          @Size(max = 64) String grantedBy) {
    }

    /**
     * Answer to a submission. {@code accepted=true}: the order is QUEUED (HTTP 202) and will be
     * executed asynchronously; follow it with GET /api/orders/{id}.
     */
    public record SubmitResponse(boolean accepted, boolean replayed, String message, OrderView order,
                                 EligibilityView revalidation) {
    }

    public record AuditView(Long id, Long transferId, String action, String description, Instant occurredAt) {
    }

    public record PolicyOverrideView(String scope, String scopeValue, BigDecimal value, String updatedBy,
                                     Instant updatedAt) {
    }

    public record PolicyCatalogItem(String key, String description, BigDecimal codeDefault,
                                    Map<String, BigDecimal> codeDefaultsByAccountType,
                                    List<PolicyOverrideView> overrides) {
    }

    public record EffectivePolicy(String key, BigDecimal value, String source) {
    }
}
