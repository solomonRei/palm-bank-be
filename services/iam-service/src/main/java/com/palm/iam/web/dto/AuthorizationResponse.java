package com.palm.iam.web.dto;

import com.palm.iam.model.AuthorizationStatus;
import com.palm.iam.model.AuthorizationType;

import java.math.BigDecimal;
import java.time.Instant;

public record AuthorizationResponse(Long id, Long accountId, AuthorizationType type, Long payeeAccountId,
                                    String assetCode, BigDecimal maxAmount, Instant validFrom, Instant validUntil,
                                    AuthorizationStatus status, boolean signedByAllOwners,
                                    boolean medallionGuaranteed, String consumedByTransferRef, Instant createdAt,
                                    String uploadedBy, String reviewedBy, Instant reviewedAt, String reviewNote) {
}
