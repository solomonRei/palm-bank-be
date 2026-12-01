package com.palm.eligibility.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.domain.ach.AchRequest;
import com.palm.domain.model.TransferRequest;
import com.palm.eligibility.persistence.OrderEntity;
import com.palm.eligibility.persistence.OrderLegEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Order entity -> the request shapes the domain rule chains work on. */
@Component
@RequiredArgsConstructor
public class OrderMapper {

    private final ObjectMapper objectMapper;

    public TransferRequest toTransferRequest(OrderEntity e) {
        return TransferRequest.builder()
                .id(e.getId())
                .fromAccountId(e.getFromAccountId())
                .toAccountId(e.getToAccountId())
                .assetCode(e.getAssetCode())
                .quantity(e.getQuantity())
                .createdBy(e.getCreatedBy())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }

    /** One transaction of a multi-asset journal, checked as a journal of its own (same order id). */
    public TransferRequest toTransferRequest(OrderEntity e, OrderLegEntity leg) {
        return TransferRequest.builder()
                .id(e.getId())
                .fromAccountId(e.getFromAccountId())
                .toAccountId(e.getToAccountId())
                .assetCode(leg.getAssetCode())
                .quantity(leg.getQuantity())
                .createdBy(e.getCreatedBy())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }

    public AchRequest toAchRequest(OrderEntity e) {
        return new AchRequest(e.getId(), e.achAccountId(), e.getBankRelationshipId(), e.getOrderType().achDirection(),
                e.getQuantity(), e.getAssetCode(), e.getIraTaxYear());
    }

    public String toJson(EligibilityView view) {
        try {
            return objectMapper.writeValueAsString(view);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public EligibilityView fromJson(String json) {
        if (json == null) return null;
        try {
            return objectMapper.readValue(json, EligibilityView.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
