package com.palm.domain.ach;

import java.time.Instant;

/**
 * Read-only view of a linked bank account (owned by IAM).
 *
 * @param ownerNameMatches the name on the bank account matches a beneficial owner of the brokerage
 *                         account (first-party); ACH is allowed only first-party
 */
public record BankRelationshipSnapshot(Long id,
                                       Long accountId,
                                       BankRelationshipStatus status,
                                       boolean ownerNameMatches,
                                       String bankName,
                                       String accountNumberLast4,
                                       Instant approvedAt) {
}
