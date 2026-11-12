package com.palm.domain.eligibility.chain;

import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.eligibility.TransferCategory;
import com.palm.domain.model.Asset;
import com.palm.domain.model.TransferRequest;
import com.palm.domain.policy.Policies;
import com.palm.domain.policy.PolicyKey;
import com.palm.domain.port.AccountDataPort;
import com.palm.domain.port.AccountSnapshot;
import com.palm.domain.port.AssetCatalog;
import com.palm.domain.port.AuthorizationPort;
import com.palm.domain.port.TransferHistoryPort;
import com.palm.domain.rules.RuleContext;
import com.palm.domain.rules.RuleEnvironment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Data shared by chain handlers and the asset strategy during one eligibility check.
 * Handlers load data into the context and add reasons to the result builder.
 */
public class ValidationContext implements RuleContext {

    private final TransferRequest request;
    private final RuleEnvironment env;
    private final Instant now;
    private final EligibilityResult.Builder result;

    private AccountSnapshot sender;
    private AccountSnapshot receiver;
    private Asset asset;
    private TransferCategory category;
    private boolean stopped;

    public ValidationContext(TransferRequest request, RuleEnvironment env, Instant now, EligibilityResult.Builder result) {
        this.request = Objects.requireNonNull(request);
        this.env = Objects.requireNonNull(env);
        this.now = Objects.requireNonNull(now);
        this.result = Objects.requireNonNull(result);
    }

    public ValidationContext(TransferRequest request, AccountDataPort accounts, AssetCatalog assets,
                             TransferHistoryPort history, Instant now, EligibilityResult.Builder result) {
        this(request, new RuleEnvironment(accounts, assets, history, AuthorizationPort.NONE, Policies.DEFAULTS), now, result);
    }

    public ValidationContext(TransferRequest request, AccountDataPort accounts, AssetCatalog assets,
                             TransferHistoryPort history, AuthorizationPort authorizations, Instant now,
                             EligibilityResult.Builder result) {
        this(request, new RuleEnvironment(accounts, assets, history, authorizations, Policies.DEFAULTS), now, result);
    }

    public AuthorizationPort authorizations() {
        return env.authorizations();
    }

    public Policies policies() {
        return env.policies();
    }

    /** Effective policy value for the sender account (falls back to the global value). */
    public BigDecimal policy(PolicyKey key) {
        return env.policies().value(key, sender);
    }

    /** Category set by {@link IraRulesHandler}; STANDARD until classified. */
    public TransferCategory category() {
        return category == null ? TransferCategory.STANDARD : category;
    }

    void setCategory(TransferCategory category) {
        this.category = category;
        result.category(category);
    }

    public TransferHistoryPort history() {
        return env.history();
    }

    /** Moment of the check; rules that depend on time (daily limit, duplicate window) use it. */
    public Instant now() {
        return now;
    }

    public void reject(ReasonCode code, String message, String rule) {
        result.addReason(code, message, rule);
    }

    public TransferRequest request() {
        return request;
    }

    public AccountDataPort accounts() {
        return env.accounts();
    }

    public AssetCatalog assets() {
        return env.assets();
    }

    @Override
    public EligibilityResult.Builder result() {
        return result;
    }

    public Optional<AccountSnapshot> sender() {
        return Optional.ofNullable(sender);
    }

    public Optional<AccountSnapshot> receiver() {
        return Optional.ofNullable(receiver);
    }

    public Optional<Asset> asset() {
        return Optional.ofNullable(asset);
    }

    void setSender(AccountSnapshot sender) {
        this.sender = sender;
    }

    void setReceiver(AccountSnapshot receiver) {
        this.receiver = receiver;
    }

    void setAsset(Asset asset) {
        this.asset = asset;
    }

    @Override
    public boolean isStopped() {
        return stopped;
    }

    @Override
    public void stop(String rule) {
        this.stopped = true;
        result.stoppedAtRule(rule);
    }
}
