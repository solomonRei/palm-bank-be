package com.palm.service.mappers;

import com.palm.domain.eligibility.Reason;
import com.palm.domain.eligibility.ReasonCode;
import com.palm.domain.model.TransferRequest;
import com.palm.persistence.model.ReasonEmbeddable;
import com.palm.persistence.model.TransferEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class TransferMapper {

    public TransferRequest toModel(TransferEntity e) {
        return TransferRequest.builder()
                .id(e.getId())
                .fromAccountId(e.getFromAccountId())
                .toAccountId(e.getToAccountId())
                .assetCode(e.getAssetCode())
                .quantity(e.getQuantity())
                .status(e.getStatus())
                .createdAt(e.getCreatedAt())
                .createdBy(e.getCreatedBy())
                .updatedAt(e.getUpdatedAt())
                .templateId(e.getTemplateId())
                .instructions(new ArrayList<>(e.getInstructions()))
                .lastDecision(e.getLastDecision())
                .lastCheckedAt(e.getLastCheckedAt())
                .rulesVersion(e.getRulesVersion())
                .lastReasons(e.getLastReasons().stream()
                        .map(r -> new Reason(ReasonCode.valueOf(r.getCode()), r.getMessage(), r.getRuleName()))
                        .collect(java.util.stream.Collectors.toCollection(ArrayList::new)))
                .approvalRequired(e.isApprovalRequired())
                .approvedBy(e.getApprovedBy())
                .approvedAt(e.getApprovedAt())
                .executedAt(e.getExecutedAt())
                .executionKey(e.getExecutionKey())
                .settlementNote(e.getSettlementNote())
                .build();
    }

    public List<TransferRequest> toModel(List<TransferEntity> entities) {
        return entities.stream().map(this::toModel).toList();
    }

    /** Creates a new entity from a new (not yet persisted) domain request. */
    public TransferEntity toNewEntity(TransferRequest r) {
        TransferEntity e = new TransferEntity();
        e.setFromAccountId(r.getFromAccountId());
        e.setToAccountId(r.getToAccountId());
        e.setAssetCode(r.getAssetCode());
        e.setQuantity(r.getQuantity());
        e.setCreatedAt(r.getCreatedAt());
        e.setCreatedBy(r.getCreatedBy());
        e.setTemplateId(r.getTemplateId());
        e.setInstructions(new ArrayList<>(r.getInstructions()));
        copyState(r, e);
        return e;
    }

    /** Writes the mutable state (status, result, execution) of the domain object to the entity. */
    public void copyState(TransferRequest r, TransferEntity e) {
        e.setStatus(r.getStatus());
        e.setUpdatedAt(r.getUpdatedAt());
        e.setLastDecision(r.getLastDecision());
        e.setLastCheckedAt(r.getLastCheckedAt());
        e.setRulesVersion(r.getRulesVersion());
        e.getLastReasons().clear();
        r.getLastReasons().forEach(reason ->
                e.getLastReasons().add(new ReasonEmbeddable(reason.code().name(), reason.message(), reason.rule())));
        e.setApprovalRequired(r.isApprovalRequired());
        e.setApprovedBy(r.getApprovedBy());
        e.setApprovedAt(r.getApprovedAt());
        e.setExecutedAt(r.getExecutedAt());
        e.setExecutionKey(r.getExecutionKey());
        e.setSettlementNote(r.getSettlementNote());
    }
}
