package com.palm.iam.web.dto;

import com.palm.iam.model.BankAccountType;
import com.palm.iam.model.BankRelationshipStatus;

import java.time.Instant;

/** ACH relationship as seen by clients and other services; the bank account number is masked to its last 4. */
public record BankRelationshipResponse(Long id, Long accountId, BankRelationshipStatus status, String accountOwnerName,
                                       boolean ownerNameMatches, String bankName, String routingNumber,
                                       String accountNumberLast4, BankAccountType bankAccountType, String nickname,
                                       Instant createdAt, Instant approvedAt, int verificationAttempts) {
}
