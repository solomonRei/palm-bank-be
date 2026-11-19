package com.palm.api.responses;

import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.model.AssetType;
import com.palm.domain.model.Decision;

import java.time.Instant;
import java.util.List;

public record EligibilityResponse(Long transferId,
                                  Decision decision,
                                  boolean approvalRequired,
                                  List<ReasonResponse> reasons,
                                  List<ConditionResponse> conditions,
                                  List<String> checkedRules,
                                  String stoppedAtRule,
                                  AssetType assetType,
                                  String strategy,
                                  Instant checkedAt,
                                  String rulesVersion) {

    public record ConditionResponse(String code, String message, String rule) {
    }

    public static EligibilityResponse from(EligibilityResult r) {
        return new EligibilityResponse(r.getTransferId(), r.getDecision(), r.isApprovalRequired(),
                r.getReasons().stream().map(ReasonResponse::from).toList(),
                r.getConditions().stream().map(c -> new ConditionResponse(c.code().name(), c.message(), c.rule())).toList(),
                r.getCheckedRules(),
                r.getStoppedAtRule().orElse(null), r.getAssetType().orElse(null), r.getStrategy().orElse(null),
                r.getCheckedAt(), r.getRulesVersion());
    }
}
