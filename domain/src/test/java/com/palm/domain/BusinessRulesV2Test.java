package com.palm.domain;

import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.support.Evaluation;
import com.palm.domain.support.InMemoryAccounts;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static com.palm.domain.support.Evaluation.codes;
import static com.palm.domain.support.Evaluation.evaluate;
import static com.palm.domain.support.Evaluation.request;
import static org.assertj.core.api.Assertions.assertThat;

/** Second set of business rules: frozen accounts, suspended assets, daily limit, duplicates, approval. */
class BusinessRulesV2Test {

    private final InMemoryAccounts data = InMemoryAccounts.standard();

    @Test
    void frozenAccountCanReceiveButCannotSend() {
        assertThat(evaluate(data, request(3, 8, "USD", "10")).isEligible()).isTrue();
        assertThat(codes(evaluate(data, request(8, 3, "USD", "10")))).containsExactly(ReasonCode.SENDER_ACCOUNT_NOT_ACTIVE);
    }

    @Test
    void suspendedAssetIsRejected() {
        assertThat(codes(evaluate(data, request(3, 4, "EDU-HALT", "1")))).contains(ReasonCode.ASSET_SUSPENDED);
    }

    @Test
    void dailyLimitCountsTransfersAlreadyExecutedToday() {
        data.executedToday = new BigDecimal("4900");        // CURRENT limit is 5000
        data.add(10, com.palm.domain.model.AccountType.CURRENT, com.palm.domain.model.AccountStatus.ACTIVE, "USD",
                java.util.Map.of("USD", "9000"));
        EligibilityResult over = evaluate(data, request(10, 2, "USD", "200"));
        assertThat(codes(over)).containsExactly(ReasonCode.DAILY_LIMIT_EXCEEDED);
        assertThat(over.getReasons().get(0).message()).contains("already sent today 4900");
        assertThat(data.lastHistorySince).isEqualTo(Instant.parse("2026-12-01T00:00:00Z")); // start of the UTC day

        assertThat(evaluate(data, request(10, 2, "USD", "100")).isEligible()).isTrue();   // exactly 5000 is allowed
    }

    @Test
    void dailyLimitDependsOnAccountTypeAndIsCashOnly() {
        data.executedToday = new BigDecimal("4900");
        assertThat(evaluate(data, request(3, 4, "USD", "200")).isEligible()).isTrue();      // BROKERAGE limit 50000
        assertThat(evaluate(data, request(3, 4, "EDU-ACME", "10")).isEligible()).isTrue();  // securities: no daily limit
    }

    @Test
    void recentlyExecutedIdenticalTransferIsADuplicate() {
        data.duplicateId = 77L;
        EligibilityResult result = evaluate(data, request(1, 2, "USD", "10"));
        assertThat(codes(result)).containsExactly(ReasonCode.DUPLICATE_TRANSFER);
        assertThat(result.getReasons().get(0).message()).contains("#77");
    }

    @Test
    void largeTransfersNeedApprovalAsAConditionNotAReason() {
        EligibilityResult largeCash = evaluate(data, request(3, 4, "USD", "3000"));
        assertThat(largeCash.isEligible()).isTrue();
        assertThat(largeCash.isApprovalRequired()).isTrue();

        assertThat(evaluate(data, request(3, 4, "USD", "2999.99")).isApprovalRequired()).isFalse();

        EligibilityResult largeDelivery = evaluate(data, request(3, 4, "EDU-ACME", "100"));
        assertThat(largeDelivery.isEligible()).isTrue();
        assertThat(largeDelivery.isApprovalRequired()).isTrue();
        assertThat(evaluate(data, request(3, 4, "EDU-ACME", "99")).isApprovalRequired()).isFalse();
    }

    @Test
    void ineligibleResultCarriesNoApprovalCondition() {
        EligibilityResult result = evaluate(data, request(3, 2, "USD", "6000")); // more than 5000 available
        assertThat(result.isEligible()).isFalse();
        assertThat(result.isApprovalRequired()).isFalse();
    }

    @Test
    void evaluationUsesTheSameMomentAsTheResult() {
        assertThat(evaluate(data, request(1, 2, "USD", "1")).getCheckedAt()).isEqualTo(Evaluation.NOW);
    }
}
