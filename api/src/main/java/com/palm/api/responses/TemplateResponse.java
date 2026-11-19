package com.palm.api.responses;

import com.palm.domain.model.TransferTemplate;

import java.math.BigDecimal;
import java.util.List;

public record TemplateResponse(Long id, String name, Long fromAccountId, Long toAccountId, String assetCode,
                               BigDecimal quantity, List<String> instructions) {
    public static TemplateResponse from(TransferTemplate t) {
        return new TemplateResponse(t.getId(), t.getName(), t.getFromAccountId(), t.getToAccountId(), t.getAssetCode(),
                t.getQuantity().stripTrailingZeros(), t.getInstructions());
    }
}
