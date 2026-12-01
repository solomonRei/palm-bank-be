package com.palm.eligibility.service;

import com.palm.domain.eligibility.Condition;
import com.palm.domain.eligibility.ConditionCode;
import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.eligibility.WarningCode;
import com.palm.eligibility.client.IamClient;
import com.palm.eligibility.client.RemoteServiceException;
import com.palm.eligibility.client.dto.IamDtos.Authorization;
import com.palm.eligibility.persistence.DocumentOverrideEntity;
import com.palm.eligibility.service.EligibilityEvaluator.Evaluation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Document rule of the microservice edition. The rule chains report missing documents as DOCUMENT
 * conditions; here they become a negative decision:
 * <ul>
 *   <li>no override → reason {@link ReasonCode#DOCUMENT_REQUIRED} (INELIGIBLE). If a matching document was
 *       uploaded but is still waiting for ADA review, the item says so ({@code PENDING_ADA});</li>
 *   <li>Home Office override for this order and condition → warning {@link WarningCode#DOCUMENT_OVERRIDDEN},
 *       the order stays ELIGIBLE.</li>
 * </ul>
 * Once the document is ADA_APPROVED in IAM, the chain no longer raises the condition and a re-check passes.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocumentGate {

    public static final String RULE = "DocumentGate";

    public enum Status { MISSING, PENDING_ADA, OVERRIDDEN }

    /** One required document and where it stands. */
    public record Requirement(String code, String message, Status status, Long pendingAuthorizationId,
                              Long overrideId, String overriddenBy, String overrideReason) {
    }

    public record Gated(Evaluation evaluation, List<Requirement> documents) {
        public EligibilityResult result() {
            return evaluation.result();
        }
    }

    private final IamClient iam;

    /**
     * @param documentAccountId account whose documents count (the sender), may be null
     * @param overrides         active overrides of the order (empty for dry runs)
     */
    public Gated apply(Evaluation evaluation, Long documentAccountId, Collection<DocumentOverrideEntity> overrides) {
        EligibilityResult r = evaluation.result();
        List<Condition> docs = r.getMissingDocuments();
        if (docs.isEmpty()) {
            return new Gated(evaluation, List.of());
        }
        Map<String, DocumentOverrideEntity> byCode = overrides.stream()
                .collect(Collectors.toMap(DocumentOverrideEntity::getConditionCode, Function.identity(), (a, b) -> b));
        List<Authorization> pending = pendingDocuments(documentAccountId);

        EligibilityResult.Builder b = EligibilityResult.builder()
                .transferId(r.getTransferId()).rulesVersion(r.getRulesVersion()).checkedAt(r.getCheckedAt());
        r.getCheckedRules().forEach(b::addCheckedRule);
        b.addCheckedRule(RULE);
        r.getCategory().ifPresent(b::category);
        r.getAssetType().ifPresent(b::assetType);
        r.getStrategy().ifPresent(b::strategy);
        r.getStoppedAtRule().ifPresent(b::stoppedAtRule);
        r.getAuthorization().ifPresent(b::authorization);
        r.getReasons().forEach(x -> b.addReason(x.code(), x.message(), x.rule()));
        r.getWarnings().forEach(x -> b.addWarning(x.code(), x.message(), x.rule()));
        r.getConditions().stream().filter(c -> c.code().kind() != ConditionCode.Kind.DOCUMENT)
                .forEach(c -> b.addCondition(c.code(), c.message(), c.rule()));

        List<Requirement> items = new ArrayList<>();
        for (Condition c : docs) {
            String code = c.code().name();
            DocumentOverrideEntity o = byCode.get(code);
            if (o != null) {
                b.addWarning(WarningCode.DOCUMENT_OVERRIDDEN, code + " overridden by " + o.getGrantedBy()
                        + ": " + o.getReason(), RULE);
                items.add(new Requirement(code, c.message(), Status.OVERRIDDEN, null, o.getId(), o.getGrantedBy(),
                        o.getReason()));
                continue;
            }
            Optional<Authorization> waiting = pending.stream().filter(a -> matches(c.code(), a)).findFirst();
            String message = code + ": " + c.message() + waiting
                    .map(a -> " (" + a.type() + " #" + a.id() + " is waiting for ADA review)").orElse("");
            b.addReason(ReasonCode.DOCUMENT_REQUIRED, message, c.rule());
            items.add(new Requirement(code, c.message(), waiting.isPresent() ? Status.PENDING_ADA : Status.MISSING,
                    waiting.map(Authorization::id).orElse(null), null, null, null));
        }
        return new Gated(new Evaluation(b.build(), evaluation.receiverOwnerPartyId()), List.copyOf(items));
    }

    private List<Authorization> pendingDocuments(Long accountId) {
        if (accountId == null) {
            return List.of();
        }
        try {
            return iam.authorizations(accountId).stream().filter(a -> "ADA_PENDING".equals(a.status())).toList();
        } catch (RemoteServiceException e) {
            log.warn("Cannot read documents of account {} for the ADA hint: {}", accountId, e.getMessage());
            return List.of();
        }
    }

    /** Which uploaded document would satisfy the condition once approved. */
    private static boolean matches(ConditionCode code, Authorization a) {
        return switch (code) {
            case IRA_DISTRIBUTION_FORM_REQUIRED -> "IRA_DISTRIBUTION_FORM".equals(a.type());
            case LOA_REQUIRED, ALL_OWNER_SIGNATURES_REQUIRED, MEDALLION_GUARANTEE_REQUIRED ->
                    "LOA".equals(a.type()) || "SLOA".equals(a.type());
            default -> false;
        };
    }
}
