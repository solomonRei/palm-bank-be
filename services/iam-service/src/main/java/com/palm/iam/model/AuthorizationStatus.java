package com.palm.iam.model;

/**
 * ADA (Account Document Approval) lifecycle of a document on file:
 * uploaded as ADA_PENDING, reviewed by Home Office to ADA_APPROVED or ADA_REJECTED.
 * Only ADA_APPROVED documents count for eligibility. ADA_EXPIRED is never stored: it is reported for an
 * approved document whose validUntil has passed. USED = one-time LOA consumed by a transfer; REVOKED = withdrawn.
 */
public enum AuthorizationStatus {
    ADA_PENDING, ADA_APPROVED, ADA_REJECTED, ADA_EXPIRED, USED, REVOKED;

    public boolean isFinal() {
        return this == USED || this == REVOKED || this == ADA_REJECTED;
    }
}
