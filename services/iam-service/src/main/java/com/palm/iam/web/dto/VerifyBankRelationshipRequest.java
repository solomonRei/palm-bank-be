package com.palm.iam.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record VerifyBankRelationshipRequest(@NotNull @Size(min = 2, max = 2) List<@NotNull BigDecimal> amounts) {
}
