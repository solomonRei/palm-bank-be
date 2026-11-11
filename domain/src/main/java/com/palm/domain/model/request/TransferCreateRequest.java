package com.palm.domain.model.request;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * New transfer request. Business validity (positive amount, balances, ...) is NOT checked here:
 * the request is stored as DRAFT and the eligibility check explains every problem.
 * Only the technical format is validated: up to 15 integer and 4 fraction digits.
 * {@code createdBy} is the (fictional) operator login, default "operator"; used by the four-eyes rule.
 */
public record TransferCreateRequest(
        @NotNull Long fromAccountId,
        @NotNull Long toAccountId,
        @NotBlank @Size(max = 32) String assetCode,
        @NotNull @Digits(integer = 15, fraction = 4) BigDecimal quantity,
        @Size(max = 10) List<@Size(max = 255) String> instructions,
        @Size(max = 64) String createdBy) {
}
