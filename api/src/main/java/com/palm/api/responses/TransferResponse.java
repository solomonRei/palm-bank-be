package com.palm.api.responses;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.palm.domain.model.Decision;
import com.palm.domain.model.TransferRequest;
import com.palm.domain.model.TransferStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record TransferResponse(Long id,
                               Long fromAccountId,
                               Long toAccountId,
                               String assetCode,
                               BigDecimal quantity,
                               TransferStatus status,
                               List<TransferStatus> allowedNextStatuses,
                               Instant createdAt,
                               String createdBy,
                               Instant updatedAt,
                               Long templateId,
                               List<String> instructions,
                               Decision lastDecision,
                               Instant lastCheckedAt,
                               String rulesVersion,
                               List<ReasonResponse> reasons,
                               boolean approvalRequired,
                               String approvedBy,
                               Instant approvedAt,
                               Instant executedAt,
                               String settlementNote,
                               List<AuditEventResponse> history) {

    public static TransferResponse from(TransferRequest t) {
        return from(t, null);
    }

    public static TransferResponse from(TransferRequest t, List<AuditEventResponse> history) {
        List<TransferStatus> next = Arrays.stream(TransferStatus.values()).filter(t.getStatus()::canTransitionTo).toList();
        return new TransferResponse(t.getId(), t.getFromAccountId(), t.getToAccountId(), t.getAssetCode(),
                t.getQuantity().stripTrailingZeros(), t.getStatus(), next, t.getCreatedAt(), t.getCreatedBy(), t.getUpdatedAt(),
                t.getTemplateId(), t.getInstructions(), t.getLastDecision(), t.getLastCheckedAt(), t.getRulesVersion(),
                t.getLastReasons().stream().map(ReasonResponse::from).toList(),
                t.isApprovalRequired(), t.getApprovedBy(), t.getApprovedAt(),
                t.getExecutedAt(), t.getSettlementNote(), history);
    }
}
