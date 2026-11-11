package com.palm.domain.model.request;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record TemplateRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull Long fromAccountId,
        Long toAccountId,
        @NotBlank @Size(max = 32) String assetCode,
        @NotNull @Digits(integer = 15, fraction = 4) BigDecimal quantity,
        @Size(max = 10) List<@Size(max = 255) String> instructions) {
}
