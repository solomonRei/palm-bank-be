package com.palm.portfolio.web.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * @param transferRef idempotency key of the settlement (e.g. "TR-15")
 * @param category    STANDARD (default), IRA_CONTRIBUTION, IRA_DISTRIBUTION, IRA_TRANSFER, ROTH_CONVERSION
 */
public record SettlementRequest(@NotBlank @Size(max = 64) String transferRef,
                                @NotNull Long fromAccountId,
                                @NotNull Long toAccountId,
                                @NotBlank @Size(max = 32) String assetCode,
                                @NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal quantity,
                                @Pattern(regexp = "STANDARD|IRA_CONTRIBUTION|IRA_DISTRIBUTION|IRA_TRANSFER|ROTH_CONVERSION")
                                String category) {
}
