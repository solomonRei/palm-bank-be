package com.palm.domain.eligibility;

import com.palm.domain.model.AssetType;
import com.palm.domain.model.Decision;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * PATTERN: Builder (creational).
 * <p>
 * Immutable result of an eligibility check. It is filled step by step by several rules
 * (chain handlers and an asset strategy) through {@link Builder}; {@link Builder#build()}
 * validates mandatory fields and derives the decision from the collected reasons.
 */
public final class EligibilityResult {

    private final Long transferId;
    private final Decision decision;
    private final List<Reason> reasons;
    private final List<Condition> conditions;
    private final List<Warning> warnings;
    private final TransferCategory category;
    private final AuthorizationRef authorization;
    private final List<String> checkedRules;
    private final AssetType assetType;
    private final String strategy;
    private final String stoppedAtRule;
    private final Instant checkedAt;
    private final String rulesVersion;

    private EligibilityResult(Builder b) {
        this.transferId = b.transferId;
        this.reasons = List.copyOf(b.reasons);
        // conditions only make sense for a positive decision
        this.conditions = b.reasons.isEmpty() ? List.copyOf(b.conditions) : List.of();
        this.warnings = b.reasons.isEmpty() ? List.copyOf(b.warnings) : List.of();
        this.category = b.category;
        this.authorization = b.reasons.isEmpty() ? b.authorization : null;
        this.checkedRules = List.copyOf(b.checkedRules);
        this.assetType = b.assetType;
        this.strategy = b.strategy;
        this.stoppedAtRule = b.stoppedAtRule;
        this.checkedAt = b.checkedAt;
        this.rulesVersion = b.rulesVersion;
        this.decision = reasons.isEmpty() ? Decision.ELIGIBLE : Decision.INELIGIBLE;
    }

    public static Builder builder() {
        return new Builder();
    }

    public boolean isEligible() {
        return decision == Decision.ELIGIBLE;
    }

    public Long getTransferId() {
        return transferId;
    }

    public Decision getDecision() {
        return decision;
    }

    public List<Reason> getReasons() {
        return reasons;
    }

    public List<Condition> getConditions() {
        return conditions;
    }

    /** ELIGIBLE, but execution needs a four-eyes approval first. */
    public boolean isApprovalRequired() {
        return conditions.stream().anyMatch(c -> c.code() == ConditionCode.APPROVAL_REQUIRED);
    }

    /** DOCUMENT conditions: execution is blocked until the documents are on file in IAM. */
    public List<Condition> getMissingDocuments() {
        return conditions.stream().filter(c -> c.code().kind() == ConditionCode.Kind.DOCUMENT).toList();
    }

    public List<Warning> getWarnings() {
        return warnings;
    }

    public Optional<TransferCategory> getCategory() {
        return Optional.ofNullable(category);
    }

    public Optional<AuthorizationRef> getAuthorization() {
        return Optional.ofNullable(authorization);
    }

    public List<String> getCheckedRules() {
        return checkedRules;
    }

    public Optional<AssetType> getAssetType() {
        return Optional.ofNullable(assetType);
    }

    public Optional<String> getStrategy() {
        return Optional.ofNullable(strategy);
    }

    public Optional<String> getStoppedAtRule() {
        return Optional.ofNullable(stoppedAtRule);
    }

    public Instant getCheckedAt() {
        return checkedAt;
    }

    public String getRulesVersion() {
        return rulesVersion;
    }

    public static final class Builder {
        private Long transferId;
        private final List<Reason> reasons = new ArrayList<>();
        private final List<Condition> conditions = new ArrayList<>();
        private final List<Warning> warnings = new ArrayList<>();
        private TransferCategory category;
        private AuthorizationRef authorization;
        private final List<String> checkedRules = new ArrayList<>();
        private AssetType assetType;
        private String strategy;
        private String stoppedAtRule;
        private Instant checkedAt;
        private String rulesVersion;

        private Builder() {
        }

        public Builder transferId(Long transferId) {
            this.transferId = transferId;
            return this;
        }

        public Builder addReason(ReasonCode code, String message, String rule) {
            reasons.add(new Reason(code, message, rule));
            return this;
        }

        public Builder addCondition(ConditionCode code, String message, String rule) {
            conditions.add(new Condition(code, message, rule));
            return this;
        }

        public Builder addWarning(WarningCode code, String message, String rule) {
            warnings.add(new Warning(code, message, rule));
            return this;
        }

        public boolean hasCondition(ConditionCode code) {
            return conditions.stream().anyMatch(c -> c.code() == code);
        }

        public Builder category(TransferCategory category) {
            this.category = category;
            return this;
        }

        public Builder authorization(AuthorizationRef authorization) {
            this.authorization = authorization;
            return this;
        }

        public Builder addCheckedRule(String rule) {
            checkedRules.add(rule);
            return this;
        }

        public Builder assetType(AssetType assetType) {
            this.assetType = assetType;
            return this;
        }

        public Builder strategy(String strategy) {
            this.strategy = strategy;
            return this;
        }

        public Builder stoppedAtRule(String rule) {
            this.stoppedAtRule = rule;
            return this;
        }

        public Builder checkedAt(Instant checkedAt) {
            this.checkedAt = checkedAt;
            return this;
        }

        public Builder rulesVersion(String rulesVersion) {
            this.rulesVersion = rulesVersion;
            return this;
        }

        /** Validates mandatory fields and creates the immutable result. */
        public EligibilityResult build() {
            List<String> missing = new ArrayList<>();
            if (transferId == null) missing.add("transferId");
            if (checkedAt == null) missing.add("checkedAt");
            if (rulesVersion == null || rulesVersion.isBlank()) missing.add("rulesVersion");
            if (checkedRules.isEmpty()) missing.add("checkedRules (at least one rule must be evaluated)");
            if (!missing.isEmpty()) {
                throw new IllegalStateException("EligibilityResult is incomplete, missing: " + String.join(", ", missing));
            }
            return new EligibilityResult(this);
        }
    }
}
