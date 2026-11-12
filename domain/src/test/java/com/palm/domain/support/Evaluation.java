package com.palm.domain.support;

import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.eligibility.chain.AccountStatusHandler;
import com.palm.domain.eligibility.chain.AccountsExistHandler;
import com.palm.domain.eligibility.chain.AssetActiveHandler;
import com.palm.domain.eligibility.chain.DuplicateTransferHandler;
import com.palm.domain.eligibility.chain.AssetKnownHandler;
import com.palm.domain.eligibility.chain.BalanceHandler;
import com.palm.domain.eligibility.chain.DistinctAccountsHandler;
import com.palm.domain.eligibility.chain.PositiveAmountHandler;
import com.palm.domain.eligibility.chain.ReceiverSupportsAssetHandler;
import com.palm.domain.eligibility.chain.ValidationContext;
import com.palm.domain.eligibility.chain.ValidationHandler;
import com.palm.domain.eligibility.strategy.AssetStrategyResolver;
import com.palm.domain.eligibility.strategy.CashEligibilityStrategy;
import com.palm.domain.eligibility.strategy.SecurityEligibilityStrategy;
import com.palm.domain.model.TransferRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Mirrors the production wiring (PatternConfig + EligibilityEvaluator) for pure domain tests. */
public final class Evaluation {

    public static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private Evaluation() {
    }

    public static ValidationHandler chain() {
        ValidationHandler head = new AccountsExistHandler();
        head.linkWith(new DistinctAccountsHandler())
                .linkWith(new AccountStatusHandler())
                .linkWith(new PositiveAmountHandler())
                .linkWith(new AssetKnownHandler())
                .linkWith(new AssetActiveHandler())
                .linkWith(new ReceiverSupportsAssetHandler())
                .linkWith(new BalanceHandler())
                .linkWith(new DuplicateTransferHandler());
        return head;
    }

    public static TransferRequest request(long from, long to, String asset, String qty) {
        return TransferRequest.draft(from, to, asset, new BigDecimal(qty), NOW).toBuilder().id(42L).build();
    }

    public static EligibilityResult evaluate(InMemoryAccounts data, TransferRequest request) {
        AssetStrategyResolver resolver = new AssetStrategyResolver(
                List.of(new CashEligibilityStrategy(), new SecurityEligibilityStrategy()));
        EligibilityResult.Builder builder = EligibilityResult.builder()
                .transferId(request.getId()).rulesVersion("TEST").checkedAt(NOW);
        ValidationContext ctx = new ValidationContext(request, data, data, data, NOW, builder);
        chain().handle(ctx);
        if (!ctx.isStopped() && ctx.asset().isPresent()) {
            var strategy = resolver.resolve(ctx.asset().get().getType());
            builder.strategy(strategy.name());
            strategy.evaluate(ctx);
        }
        return builder.build();
    }

    public static List<ReasonCode> codes(EligibilityResult result) {
        return result.getReasons().stream().map(r -> r.code()).toList();
    }
}
