package com.palm.domain;

import com.palm.common.exceptions.ErrorCode;
import com.palm.common.exceptions.TransferException;
import com.palm.domain.eligibility.ConditionCode;
import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.model.TransferRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Four-eyes approval rules on the domain object. */
class TransferApprovalTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private TransferRequest eligibleLargeTransfer() {
        TransferRequest r = TransferRequest.draft(3L, 4L, "USD", new BigDecimal("3000"), NOW).toBuilder()
                .id(5L).createdBy("op-anna").build();
        r.applyEligibility(EligibilityResult.builder().transferId(5L).rulesVersion("v").checkedAt(NOW)
                .addCheckedRule("CashStrategy.ApprovalThreshold")
                .addCondition(ConditionCode.APPROVAL_REQUIRED, "large", "CashStrategy").build());
        return r;
    }

    @Test
    void cannotCompleteWithoutApproval() {
        TransferRequest r = eligibleLargeTransfer();
        assertThat(r.isApprovalRequired()).isTrue();
        assertThatThrownBy(() -> r.markCompleted(NOW, "k", "n"))
                .isInstanceOfSatisfying(TransferException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.APPROVAL_REQUIRED));
    }

    @Test
    void creatorCannotApproveOwnTransfer() {
        TransferRequest r = eligibleLargeTransfer();
        assertThatThrownBy(() -> r.approve("OP-ANNA", NOW))
                .isInstanceOfSatisfying(TransferException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FOUR_EYES_VIOLATION));
    }

    @Test
    void secondOperatorApprovesOnceThenExecutionIsPossible() {
        TransferRequest r = eligibleLargeTransfer();
        r.approve("op-boris", NOW);
        assertThat(r.getApprovedBy()).isEqualTo("op-boris");
        assertThatThrownBy(() -> r.approve("op-clara", NOW))
                .isInstanceOfSatisfying(TransferException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.APPROVAL_NOT_APPLICABLE));
        r.markCompleted(NOW, "k", "done");
        assertThat(r.getStatus().name()).isEqualTo("COMPLETED");
    }

    @Test
    void smallOrDraftTransferCannotBeApproved() {
        TransferRequest draft = TransferRequest.draft(1L, 2L, "USD", BigDecimal.TEN, NOW).toBuilder().id(1L).build();
        assertThatThrownBy(() -> draft.approve("op-boris", NOW)).isInstanceOf(TransferException.class);
    }
}
