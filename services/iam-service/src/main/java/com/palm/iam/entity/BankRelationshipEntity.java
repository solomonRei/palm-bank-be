package com.palm.iam.entity;

import com.palm.iam.model.BankAccountType;
import com.palm.iam.model.BankRelationshipStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * ACH bank relationship of an account. The full bank account number is kept for the (simulated) ACH file
 * but never leaves the service: every API response carries only {@code accountNumberLast4}.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "bank_relationship")
public class BankRelationshipEntity {

    public static final int MAX_VERIFICATION_ATTEMPTS = 3;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private BankRelationshipStatus status;

    @Column(nullable = false, length = 255)
    private String accountOwnerName;

    @Column(nullable = false)
    private boolean ownerNameMatches;

    @Column(nullable = false, length = 255)
    private String bankName;

    @Column(nullable = false, length = 9)
    private String routingNumber;

    @Column(nullable = false, length = 17)
    private String accountNumber;

    @Column(name = "account_number_last4", nullable = false, length = 4)
    private String accountNumberLast4;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private BankAccountType bankAccountType;

    @Column(length = 128)
    private String nickname;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant approvedAt;

    @Column(nullable = false)
    private int verificationAttempts;

    @Version
    private long version;
}
