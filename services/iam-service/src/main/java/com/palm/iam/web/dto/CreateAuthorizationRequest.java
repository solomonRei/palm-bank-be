package com.palm.iam.web.dto;

import com.palm.iam.model.AuthorizationType;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

public record CreateAuthorizationRequest(@NotNull AuthorizationType type,
                                         Long payeeAccountId,
                                         @Size(max = 32) String assetCode,
                                         @Digits(integer = 15, fraction = 4) BigDecimal maxAmount,
                                         Instant validFrom,
                                         Instant validUntil,
                                         boolean signedByAllOwners,
                                         boolean medallionGuaranteed) {
}
