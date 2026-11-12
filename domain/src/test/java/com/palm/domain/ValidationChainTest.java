package com.palm.domain;

import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.eligibility.chain.ValidationHandler;
import com.palm.domain.support.InMemoryAccounts;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.palm.domain.support.Evaluation.codes;
import static com.palm.domain.support.Evaluation.evaluate;
import static com.palm.domain.support.Evaluation.request;
import static org.assertj.core.api.Assertions.assertThat;

/** Chain of Responsibility: order, continue/stop policy, independence of rules. */
class ValidationChainTest {

    private final InMemoryAccounts data = InMemoryAccounts.standard();

    @Test
    void chainOrderIsFixed() {
        List<String> names = new ArrayList<>();
        for (com.palm.domain.rules.RuleHandler<?> h = com.palm.domain.support.Evaluation.chain(); h != null; h = h.next()) {
            names.add(h.name());
        }
        assertThat(names).containsExactly("AccountsExist", "DistinctAccounts", "AccountStatus", "PositiveAmount",
                "AssetKnown", "AssetActive", "ReceiverSupportsAsset", "Balance", "DuplicateTransfer");
    }

    @Test
    void validCashRequestPassesAllRules() {
        EligibilityResult result = evaluate(data, request(1, 2, "USD", "500"));
        assertThat(result.isEligible()).isTrue();
        assertThat(result.getCheckedRules()).startsWith("AccountsExist", "DistinctAccounts", "AccountStatus",
                "PositiveAmount", "AssetKnown", "AssetActive", "ReceiverSupportsAsset", "Balance", "DuplicateTransfer");
        assertThat(result.getStoppedAtRule()).isEmpty();
    }

    @Test
    void insufficientFunds() {
        EligibilityResult result = evaluate(data, request(1, 2, "USD", "1000"));
        assertThat(codes(result)).containsExactly(ReasonCode.INSUFFICIENT_FUNDS);
        assertThat(result.getReasons().get(0).message()).contains("available 700").contains("requested 1000");
    }

    @Test
    void missingAccountStopsTheChainBecauseOtherRulesNeedItsData() {
        EligibilityResult result = evaluate(data, request(99, 2, "USD", "5"));
        assertThat(codes(result)).containsExactly(ReasonCode.SENDER_ACCOUNT_NOT_FOUND);
        assertThat(result.getCheckedRules()).containsExactly("AccountsExist");
        assertThat(result.getStoppedAtRule()).contains("AccountsExist");
        assertThat(result.getStrategy()).isEmpty();
    }

    @Test
    void bothAccountsMissingAreReportedTogether() {
        EligibilityResult result = evaluate(data, request(98, 99, "USD", "5"));
        assertThat(codes(result)).containsExactly(ReasonCode.SENDER_ACCOUNT_NOT_FOUND, ReasonCode.RECEIVER_ACCOUNT_NOT_FOUND);
    }

    @Test
    void unknownAssetStopsAfterCollectingEarlierIndependentErrors() {
        EligibilityResult result = evaluate(data, request(6, 2, "XYZ", "0"));
        assertThat(codes(result)).containsExactly(ReasonCode.SENDER_ACCOUNT_NOT_ACTIVE,
                ReasonCode.NON_POSITIVE_AMOUNT, ReasonCode.UNKNOWN_ASSET);
        assertThat(result.getStoppedAtRule()).contains("AssetKnown");
        assertThat(result.getCheckedRules()).doesNotContain("Balance");
    }

    @Test
    void independentErrorsAreAllCollected() {
        EligibilityResult result = evaluate(data, request(6, 7, "USD", "-5"));
        assertThat(codes(result)).contains(ReasonCode.SENDER_ACCOUNT_NOT_ACTIVE, ReasonCode.NON_POSITIVE_AMOUNT,
                ReasonCode.RECEIVER_DOES_NOT_SUPPORT_ASSET);
        assertThat(result.getStoppedAtRule()).isEmpty();
    }

    @Test
    void sameAccount() {
        assertThat(codes(evaluate(data, request(1, 1, "USD", "5")))).containsExactly(ReasonCode.SAME_ACCOUNT);
    }

    @Test
    void closedReceiver() {
        assertThat(codes(evaluate(data, request(1, 6, "USD", "5")))).containsExactly(ReasonCode.RECEIVER_ACCOUNT_NOT_ACTIVE);
    }

    @Test
    void zeroAndNegativeAmounts() {
        assertThat(codes(evaluate(data, request(1, 2, "USD", "0")))).containsExactly(ReasonCode.NON_POSITIVE_AMOUNT);
        assertThat(codes(evaluate(data, request(1, 2, "USD", "-10")))).containsExactly(ReasonCode.NON_POSITIVE_AMOUNT);
    }

    @Test
    void receiverMustAcceptAssetKind() {
        assertThat(codes(evaluate(data, request(3, 2, "EDU-ACME", "1"))))
                .containsExactly(ReasonCode.RECEIVER_DOES_NOT_SUPPORT_ASSET);
    }
}
