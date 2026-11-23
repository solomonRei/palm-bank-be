package com.palm.iam.entity;

import com.palm.iam.model.AuthorizationStatus;
import com.palm.iam.model.AuthorizationType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/** A transfer authorization document on file: LOA (single use), SLOA or IRA distribution form (standing). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "transfer_authorization")
public class AuthorizationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AuthorizationType type;

    private Long payeeAccountId;

    @Column(length = 32)
    private String assetCode;

    @Column(precision = 19, scale = 4)
    private BigDecimal maxAmount;

    @Column(nullable = false)
    private Instant validFrom;

    private Instant validUntil;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AuthorizationStatus status;

    @Column(nullable = false)
    private boolean signedByAllOwners;

    @Column(nullable = false)
    private boolean medallionGuaranteed;

    @Column(length = 64)
    private String consumedByTransferRef;

    /** Who uploaded the document (the effective user; the impersonator is in the audit log). */
    @Column(length = 64)
    private String uploadedBy;

    /** ADA review by Home Office. */
    @Column(length = 64)
    private String reviewedBy;

    private Instant reviewedAt;

    @Column(length = 500)
    private String reviewNote;

    @Column(nullable = false)
    private Instant createdAt;

    @Version
    private long version;

    public boolean isSingleUse() {
        return type == AuthorizationType.LOA;
    }

    /** Status as reported: an approved document past validUntil is ADA_EXPIRED. */
    public AuthorizationStatus effectiveStatus(Instant now) {
        return status == AuthorizationStatus.ADA_APPROVED && validUntil != null && !validUntil.isAfter(now)
                ? AuthorizationStatus.ADA_EXPIRED : status;
    }

    public boolean isValidAt(Instant at) {
        return !validFrom.isAfter(at) && (validUntil == null || validUntil.isAfter(at));
    }
}
