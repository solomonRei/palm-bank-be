package com.palm.service.eligibility;

import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.eligibility.chain.ValidationContext;
import com.palm.domain.eligibility.chain.ValidationHandler;
import com.palm.domain.eligibility.strategy.AssetEligibilityStrategy;
import com.palm.domain.eligibility.strategy.AssetStrategyResolver;
import com.palm.domain.model.Asset;
import com.palm.domain.model.TransferRequest;
import com.palm.domain.port.AccountDataPort;
import com.palm.domain.port.AssetCatalog;
import com.palm.domain.port.TransferHistoryPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * Runs the general rules (Chain of Responsibility), then the asset-specific algorithm (Strategy),
 * collecting everything into an {@link EligibilityResult} (Builder). Pure evaluation: no persistence.
 */
@Component
public class EligibilityEvaluator {

    private final ValidationHandler validationChain;
    private final AssetStrategyResolver strategyResolver;
    private final AssetCatalog assetCatalog;
    private final TransferHistoryPort transferHistory;
    private final Clock clock;
    private final String rulesVersion;

    public EligibilityEvaluator(ValidationHandler validationChain,
                                AssetStrategyResolver strategyResolver,
                                AssetCatalog assetCatalog,
                                TransferHistoryPort transferHistory,
                                Clock clock,
                                @Value("${app.rules-version:EDU-RULES-1.0}") String rulesVersion) {
        this.validationChain = validationChain;
        this.strategyResolver = strategyResolver;
        this.assetCatalog = assetCatalog;
        this.transferHistory = transferHistory;
        this.clock = clock;
        this.rulesVersion = rulesVersion;
    }

    public EligibilityResult evaluate(TransferRequest request, AccountDataPort accounts) {
        Instant now = clock.instant();
        EligibilityResult.Builder builder = EligibilityResult.builder()
                .transferId(request.getId())
                .rulesVersion(rulesVersion)
                .checkedAt(now);
        ValidationContext ctx = new ValidationContext(request, accounts, assetCatalog, transferHistory, now, builder);

        validationChain.handle(ctx);

        Optional<Asset> asset = ctx.asset();
        if (!ctx.isStopped() && asset.isPresent()) {
            AssetEligibilityStrategy strategy = strategyResolver.resolve(asset.get().getType());
            builder.strategy(strategy.name());
            strategy.evaluate(ctx);
        }
        return builder.build();
    }
}
