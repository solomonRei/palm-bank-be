package com.palm.domain;

import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.model.AssetType;
import com.palm.domain.model.Decision;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Builder pattern. */
class EligibilityResultBuilderTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    @Test
    void severalRulesAddReasonsStepByStepIntoOneImmutableResult() {
        EligibilityResult.Builder builder = EligibilityResult.builder()
                .transferId(7L).rulesVersion("EDU-1").checkedAt(NOW).assetType(AssetType.CASH).strategy("CashStrategy");
        builder.addCheckedRule("AccountStatus").addReason(ReasonCode.SENDER_ACCOUNT_NOT_ACTIVE, "closed", "AccountStatus");
        builder.addCheckedRule("Balance").addReason(ReasonCode.INSUFFICIENT_FUNDS, "not enough", "Balance");

        EligibilityResult result = builder.build();

        assertThat(result.getDecision()).isEqualTo(Decision.INELIGIBLE);
        assertThat(result.getReasons()).extracting(r -> r.code())
                .containsExactly(ReasonCode.SENDER_ACCOUNT_NOT_ACTIVE, ReasonCode.INSUFFICIENT_FUNDS);
        assertThat(result.getCheckedRules()).containsExactly("AccountStatus", "Balance");
        assertThat(result.getCheckedAt()).isEqualTo(NOW);
        assertThat(result.getStrategy()).contains("CashStrategy");
        assertThatThrownBy(() -> result.getReasons().clear()).isInstanceOf(UnsupportedOperationException.class);

        // the builder keeps working, the already built result does not change
        builder.addReason(ReasonCode.LIMIT_EXCEEDED, "late", "X");
        assertThat(result.getReasons()).hasSize(2);
    }

    @Test
    void noReasonsMeansEligible() {
        EligibilityResult result = EligibilityResult.builder().transferId(1L).rulesVersion("v").checkedAt(NOW)
                .addCheckedRule("Balance").build();
        assertThat(result.isEligible()).isTrue();
        assertThat(result.getStoppedAtRule()).isEmpty();
    }

    @Test
    void conditionsAreKeptOnlyForPositiveDecision() {
        EligibilityResult ok = EligibilityResult.builder().transferId(1L).rulesVersion("v").checkedAt(NOW)
                .addCheckedRule("CashStrategy.ApprovalThreshold")
                .addCondition(com.palm.domain.eligibility.ConditionCode.APPROVAL_REQUIRED, "large", "CashStrategy")
                .build();
        assertThat(ok.isEligible()).isTrue();
        assertThat(ok.isApprovalRequired()).isTrue();

        EligibilityResult rejected = EligibilityResult.builder().transferId(1L).rulesVersion("v").checkedAt(NOW)
                .addCheckedRule("Balance")
                .addCondition(com.palm.domain.eligibility.ConditionCode.APPROVAL_REQUIRED, "large", "CashStrategy")
                .addReason(ReasonCode.INSUFFICIENT_FUNDS, "no money", "Balance")
                .build();
        assertThat(rejected.getConditions()).isEmpty();
        assertThat(rejected.isApprovalRequired()).isFalse();
    }

    @Test
    void buildValidatesMandatoryFields() {
        assertThatThrownBy(() -> EligibilityResult.builder().build())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("transferId").hasMessageContaining("checkedAt")
                .hasMessageContaining("rulesVersion").hasMessageContaining("checkedRules");
    }
}
