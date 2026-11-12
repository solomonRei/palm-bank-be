package com.palm.domain;

import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.model.IllegalStatusTransitionException;
import com.palm.domain.model.TransferRequest;
import com.palm.domain.model.TransferStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.Instant;

import static com.palm.domain.model.TransferStatus.COMPLETED;
import static com.palm.domain.model.TransferStatus.DRAFT;
import static com.palm.domain.model.TransferStatus.ELIGIBLE;
import static com.palm.domain.model.TransferStatus.INELIGIBLE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransferStatusTest {

    @ParameterizedTest(name = "{0} -> {1} allowed={2}")
    @CsvSource({
            "DRAFT,ELIGIBLE,true", "DRAFT,INELIGIBLE,true", "DRAFT,COMPLETED,false", "DRAFT,DRAFT,false",
            "INELIGIBLE,ELIGIBLE,true", "INELIGIBLE,INELIGIBLE,true", "INELIGIBLE,COMPLETED,false",
            "ELIGIBLE,COMPLETED,true", "ELIGIBLE,INELIGIBLE,true", "ELIGIBLE,ELIGIBLE,true", "ELIGIBLE,DRAFT,false",
            "COMPLETED,ELIGIBLE,false", "COMPLETED,INELIGIBLE,false", "COMPLETED,COMPLETED,false", "COMPLETED,DRAFT,false"
    })
    void transitionTable(TransferStatus from, TransferStatus to, boolean allowed) {
        assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
    }

    @Test
    void completedIsTerminal() {
        assertThat(COMPLETED.isTerminal()).isTrue();
        assertThat(DRAFT.isTerminal()).isFalse();
    }

    @Test
    void draftCannotBeCompletedWithoutCheck() {
        TransferRequest r = TransferRequest.draft(1L, 2L, "USD", BigDecimal.TEN, Instant.now());
        assertThatThrownBy(() -> r.markCompleted(Instant.now(), "k", "n"))
                .isInstanceOf(IllegalStatusTransitionException.class);
    }

    @Test
    void ineligibleCanBecomeEligibleAfterRecheckButCompletedCannotBeRechecked() {
        TransferRequest r = TransferRequest.draft(1L, 2L, "USD", BigDecimal.TEN, Instant.now()).toBuilder().id(1L).build();
        r.applyEligibility(result(false));
        assertThat(r.getStatus()).isEqualTo(INELIGIBLE);
        r.applyEligibility(result(true));
        assertThat(r.getStatus()).isEqualTo(ELIGIBLE);
        r.markCompleted(Instant.now(), "k", "note");
        assertThat(r.getStatus()).isEqualTo(COMPLETED);
        assertThatThrownBy(() -> r.applyEligibility(result(true))).isInstanceOf(IllegalStatusTransitionException.class);
        assertThatThrownBy(() -> r.markCompleted(Instant.now(), "k", "again")).isInstanceOf(IllegalStatusTransitionException.class);
    }

    private static EligibilityResult result(boolean eligible) {
        EligibilityResult.Builder b = EligibilityResult.builder().transferId(1L).rulesVersion("T")
                .checkedAt(Instant.now()).addCheckedRule("Rule");
        if (!eligible) {
            b.addReason(com.palm.domain.eligibility.ReasonCode.INSUFFICIENT_FUNDS, "x", "Rule");
        }
        return b.build();
    }
}
