package com.palm.domain.model;

import com.palm.common.exceptions.ErrorCode;
import com.palm.common.exceptions.TransferException;
import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.eligibility.Reason;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Request to transfer an asset between two accounts.
 * Status changes go only through {@link #applyEligibility} and {@link #markCompleted},
 * which enforce the transitions declared in {@link TransferStatus}. Large transfers additionally
 * need a four-eyes approval ({@link #approve}) by an operator other than {@link #createdBy}.
 */
@Getter
@Builder(toBuilder = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class TransferRequest {

    public static final String DEFAULT_OPERATOR = "operator";

    private Long id;
    private Long fromAccountId;
    private Long toAccountId;
    private String assetCode;
    private BigDecimal quantity;
    @Builder.Default
    private TransferStatus status = TransferStatus.DRAFT;
    private Instant createdAt;
    /** Operator who created the request (fictional login, used by the four-eyes rule). */
    @Builder.Default
    private String createdBy = DEFAULT_OPERATOR;
    private Instant updatedAt;
    /** Template this request was created from (Prototype), if any. */
    private Long templateId;
    @Builder.Default
    private List<String> instructions = new ArrayList<>();

    private Decision lastDecision;
    private Instant lastCheckedAt;
    private String rulesVersion;
    @Builder.Default
    private List<Reason> lastReasons = new ArrayList<>();

    /** Set by the last eligibility check: ELIGIBLE with condition APPROVAL_REQUIRED. */
    private boolean approvalRequired;
    private String approvedBy;
    private Instant approvedAt;

    private Instant executedAt;
    private String executionKey;
    private String settlementNote;

    public static TransferRequest draft(Long fromAccountId, Long toAccountId, String assetCode,
                                        BigDecimal quantity, Instant now) {
        return TransferRequest.builder()
                .fromAccountId(fromAccountId)
                .toAccountId(toAccountId)
                .assetCode(assetCode)
                .quantity(quantity)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    /** Stores the check result and moves to ELIGIBLE / INELIGIBLE (allowed transitions only). */
    public void applyEligibility(EligibilityResult result) {
        TransferStatus target = result.isEligible() ? TransferStatus.ELIGIBLE : TransferStatus.INELIGIBLE;
        status.assertCanTransitionTo(target);
        status = target;
        lastDecision = result.getDecision();
        lastCheckedAt = result.getCheckedAt();
        rulesVersion = result.getRulesVersion();
        lastReasons = new ArrayList<>(result.getReasons());
        approvalRequired = result.isEligible() && result.isApprovalRequired();
        updatedAt = result.getCheckedAt();
    }

    /**
     * Four-eyes approval of a large ELIGIBLE transfer. The quantity of a request never changes,
     * so an approval stays valid for later re-checks of the same request.
     */
    public void approve(String approver, Instant at) {
        if (status != TransferStatus.ELIGIBLE || !approvalRequired) {
            throw new TransferException(ErrorCode.APPROVAL_NOT_APPLICABLE, "Transfer " + id + " is " + status
                    + (approvalRequired ? "" : " and does not require approval"));
        }
        if (isApproved()) {
            throw new TransferException(ErrorCode.APPROVAL_NOT_APPLICABLE,
                    "Transfer " + id + " was already approved by " + approvedBy);
        }
        if (approver.equalsIgnoreCase(createdBy)) {
            throw new TransferException(ErrorCode.FOUR_EYES_VIOLATION,
                    "Operator '" + approver + "' created transfer " + id + " and cannot approve it");
        }
        approvedBy = approver;
        approvedAt = at;
        updatedAt = at;
    }

    public boolean isApproved() {
        return approvedAt != null;
    }

    public void markCompleted(Instant at, String key, String note) {
        status.assertCanTransitionTo(TransferStatus.COMPLETED);
        if (approvalRequired && !isApproved()) {
            throw new TransferException(ErrorCode.APPROVAL_REQUIRED,
                    "Transfer " + id + " requires approval by a second operator before execution");
        }
        status = TransferStatus.COMPLETED;
        executedAt = at;
        executionKey = key;
        settlementNote = note;
        updatedAt = at;
    }

    public List<String> getInstructions() {
        return List.copyOf(instructions);
    }

    public List<Reason> getLastReasons() {
        return List.copyOf(lastReasons);
    }
}
