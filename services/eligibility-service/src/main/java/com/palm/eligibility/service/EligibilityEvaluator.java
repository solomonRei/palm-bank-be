package com.palm.eligibility.service;

import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.eligibility.chain.ValidationContext;
import com.palm.domain.eligibility.chain.ValidationHandler;
import com.palm.domain.eligibility.strategy.AssetEligibilityStrategy;
import com.palm.domain.eligibility.strategy.AssetStrategyResolver;
import com.palm.domain.model.TransferRequest;
import com.palm.domain.port.AccountDataPort;
import com.palm.domain.port.AccountOwner;
import com.palm.domain.port.AssetCatalog;
import com.palm.domain.policy.Policies;
import com.palm.domain.port.AuthorizationPort;
import com.palm.domain.rules.RuleEnvironment;
import com.palm.domain.port.TransferHistoryPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

/**
 * Runs the chain (general, registration and document rules), then the asset strategy, and returns
 * the immutable result built step by step (Builder). Reads only, never writes.
 */
@Component
public class EligibilityEvaluator {

    /** Result plus the receiver's primary owner (needed to count IRA contributions per person). */
    public record Evaluation(EligibilityResult result, Long receiverOwnerPartyId) {
    }

    private final ValidationHandler chain;
    private final AssetStrategyResolver strategies;
    private final AccountDataPort accounts;
    private final AssetCatalog assets;
    private final TransferHistoryPort history;
    private final AuthorizationPort authorizations;
    private final Policies policies;
    private final Clock clock;
    private final String rulesVersion;

    public EligibilityEvaluator(ValidationHandler validationChain, AssetStrategyResolver strategies,
                                AccountDataPort accounts, AssetCatalog assets, TransferHistoryPort history,
                                AuthorizationPort authorizations, Policies policies, Clock clock,
                                @Value("${app.rules-version}") String rulesVersion) {
        this.chain = validationChain;
        this.strategies = strategies;
        this.accounts = accounts;
        this.assets = assets;
        this.history = history;
        this.authorizations = authorizations;
        this.policies = policies;
        this.clock = clock;
        this.rulesVersion = rulesVersion;
    }

    public Evaluation evaluate(TransferRequest request) {
        Instant now = clock.instant();
        EligibilityResult.Builder builder = EligibilityResult.builder()
                .transferId(request.getId() == null ? 0L : request.getId())
                .rulesVersion(rulesVersion)
                .checkedAt(now);
        ValidationContext ctx = new ValidationContext(request,
                new RuleEnvironment(accounts, assets, history, authorizations, policies), now, builder);
        chain.handle(ctx);
        if (!ctx.isStopped()) {
            ctx.asset().ifPresent(asset -> {
                builder.assetType(asset.getType());
                AssetEligibilityStrategy strategy = strategies.resolve(asset.getType());
                builder.strategy(strategy.name());
                strategy.evaluate(ctx);
            });
        }
        Long ownerId = ctx.receiver().flatMap(r -> r.profile().primaryOwner()).map(AccountOwner::partyId).orElse(null);
        return new Evaluation(builder.build(), ownerId);
    }
}
