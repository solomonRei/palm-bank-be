package com.palm.iam.model;

/**
 * ACH relationship lifecycle: PENDING → APPROVED (micro-deposits verified) | REJECTED (name mismatch or
 * three failed verifications); PENDING/APPROVED → CANCELED (removed by the client). PENDING and APPROVED
 * are "active": an account has at most one active relationship.
 */
public enum BankRelationshipStatus {
    PENDING, APPROVED, REJECTED, CANCELED;

    public boolean isActive() {
        return this == PENDING || this == APPROVED;
    }
}
