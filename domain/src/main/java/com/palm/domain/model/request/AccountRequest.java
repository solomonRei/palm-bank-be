package com.palm.domain.model.request;

import com.palm.domain.model.AccountType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Creates a test account. Use fictional aliases only. */
public record AccountRequest(
        @NotBlank @Size(max = 64) String ownerAlias,
        @NotNull AccountType type,
        @NotBlank @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter currency code") String settlementCurrency) {
}
