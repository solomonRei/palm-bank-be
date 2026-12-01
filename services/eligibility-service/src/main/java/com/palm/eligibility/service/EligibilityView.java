package com.palm.eligibility.service;

import com.palm.domain.eligibility.Condition;
import com.palm.domain.eligibility.EligibilityResult;

import java.time.Instant;
import java.util.List;

/** Serializable view of an {@link EligibilityResult}; stored with the transfer and returned by the API. */
public record EligibilityView(Long transferId,
                              String decision,
                              String category,
                              List<Item> reasons,
                              List<ConditionItem> conditions,
                              List<Item> warnings,
                              AuthorizationItem authorization,
                              boolean approvalRequired,
                              List<String> missingDocuments,
                              String assetType,
                              String strategy,
                              String stoppedAtRule,
                              List<String> checkedRules,
                              Instant checkedAt,
                              String rulesVersion,
                              List<DocumentGate.Requirement> documents) {

    public record Item(String code, String message, String rule) {
    }

    public record ConditionItem(String code, String kind, String message, String rule) {
    }

    public record AuthorizationItem(Long id, String type) {
    }

    public static EligibilityView of(EligibilityResult r) {
        return of(r, List.of());
    }

    public static EligibilityView of(DocumentGate.Gated g) {
        return of(g.result(), g.documents());
    }

    /** documents: required documents with MISSING / PENDING_ADA / OVERRIDDEN status (see {@link DocumentGate}). */
    public static EligibilityView of(EligibilityResult r, List<DocumentGate.Requirement> documents) {
        return new EligibilityView(
                r.getTransferId() == 0L ? null : r.getTransferId(),
                r.getDecision().name(),
                r.getCategory().map(Enum::name).orElse(null),
                r.getReasons().stream().map(x -> new Item(x.code().name(), x.message(), x.rule())).toList(),
                r.getConditions().stream().map(EligibilityView::condition).toList(),
                r.getWarnings().stream().map(x -> new Item(x.code().name(), x.message(), x.rule())).toList(),
                r.getAuthorization().map(a -> new AuthorizationItem(a.id(), a.type().name())).orElse(null),
                r.isApprovalRequired(),
                documents == null || documents.isEmpty()
                        ? r.getMissingDocuments().stream().map(c -> c.code().name()).toList()
                        : documents.stream().filter(d -> d.status() != DocumentGate.Status.OVERRIDDEN)
                                .map(DocumentGate.Requirement::code).toList(),
                r.getAssetType().map(Enum::name).orElse(null),
                r.getStrategy().orElse(null),
                r.getStoppedAtRule().orElse(null),
                r.getCheckedRules(),
                r.getCheckedAt(),
                r.getRulesVersion(),
                documents == null ? List.of() : documents);
    }

    private static ConditionItem condition(Condition c) {
        return new ConditionItem(c.code().name(), c.code().kind().name(), c.message(), c.rule());
    }
}
