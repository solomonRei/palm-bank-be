package com.palm.domain;

import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.eligibility.strategy.AssetStrategyResolver;
import com.palm.domain.eligibility.strategy.CashEligibilityStrategy;
import com.palm.domain.eligibility.strategy.SecurityEligibilityStrategy;
import com.palm.domain.model.AssetType;
import com.palm.domain.support.InMemoryAccounts;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.palm.domain.support.Evaluation.codes;
import static com.palm.domain.support.Evaluation.evaluate;
import static com.palm.domain.support.Evaluation.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Strategy pattern: same evaluation entry point, different algorithm per asset type. */
class AssetStrategyTest {

    private final InMemoryAccounts data = InMemoryAccounts.standard();

    @Test
    void resolverSelectsStrategyByAssetType() {
        AssetStrategyResolver resolver = new AssetStrategyResolver(
                List.of(new CashEligibilityStrategy(), new SecurityEligibilityStrategy()));
        assertThat(resolver.resolve(AssetType.CASH)).isInstanceOf(CashEligibilityStrategy.class);
        assertThat(resolver.resolve(AssetType.SECURITY)).isInstanceOf(SecurityEligibilityStrategy.class);
        AssetStrategyResolver onlyCash = new AssetStrategyResolver(List.of(new CashEligibilityStrategy()));
        assertThatThrownBy(() -> onlyCash.resolve(AssetType.SECURITY)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cashAndSecurityGoThroughDifferentAlgorithms() {
        EligibilityResult cash = evaluate(data, request(3, 4, "USD", "100"));
        EligibilityResult security = evaluate(data, request(3, 4, "EDU-ACME", "10"));
        assertThat(cash.isEligible()).isTrue();
        assertThat(security.isEligible()).isTrue();
        assertThat(cash.getStrategy()).contains("CashStrategy");
        assertThat(security.getStrategy()).contains("SecurityStrategy");
        assertThat(cash.getCheckedRules()).contains("CashStrategy.CurrencyCompatible").noneMatch(r -> r.startsWith("Security"));
        assertThat(security.getCheckedRules()).contains("SecurityStrategy.WholeUnits").noneMatch(r -> r.startsWith("Cash"));
    }

    @Test
    void cashCurrencyMismatchWithoutConversion() {
        assertThat(codes(evaluate(data, request(5, 2, "EUR", "10")))).containsExactly(ReasonCode.CURRENCY_MISMATCH);
    }

    @Test
    void cashPrecisionIsTwoDecimals() {
        assertThat(codes(evaluate(data, request(1, 2, "USD", "10.005")))).containsExactly(ReasonCode.PRECISION_EXCEEDED);
        assertThat(evaluate(data, request(1, 2, "USD", "10.50")).isEligible()).isTrue();
    }

    @Test
    void cashLimit() {
        data.add(9, com.palm.domain.model.AccountType.CURRENT, com.palm.domain.model.AccountStatus.ACTIVE, "USD",
                java.util.Map.of("USD", "5000000"));
        assertThat(codes(evaluate(data, request(9, 2, "USD", "1000000.01"))))
                .containsExactly(ReasonCode.LIMIT_EXCEEDED, ReasonCode.DAILY_LIMIT_EXCEEDED);
    }

    @Test
    void securityMustBeWholeUnits() {
        assertThat(codes(evaluate(data, request(3, 4, "EDU-ACME", "1.5")))).containsExactly(ReasonCode.FRACTIONAL_SECURITY_QUANTITY);
        assertThat(evaluate(data, request(3, 4, "EDU-ACME", "2.000")).isEligible()).isTrue();
    }

    @Test
    void securityIdMustBeHeldBySender() {
        assertThat(codes(evaluate(data, request(4, 3, "EDU-ACME", "1"))))
                .containsExactly(ReasonCode.INSUFFICIENT_FUNDS, ReasonCode.SECURITY_NOT_HELD);
    }
}
