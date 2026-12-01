package com.palm.eligibility.persistence;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Home Office waives one DOCUMENT condition (e.g. LOA_REQUIRED) for one order. Revoked overrides are kept for audit. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "document_override")
public class DocumentOverrideEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long orderId;
    private String conditionCode;
    private String reason;
    private String grantedBy;
    private String impersonatedBy;
    private Instant grantedAt;
    private String revokedBy;
    private Instant revokedAt;

    public boolean isActive() {
        return revokedAt == null;
    }
}
