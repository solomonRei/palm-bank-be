package com.palm.portfolio.ledger;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

/** Settled ACH deposit money that is in the account but not yet withdrawable. */
@Getter
@NoArgsConstructor
@Entity
@Table(name = "cash_hold")
public class CashHoldEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long transactionId;

    @Column(nullable = false)
    private Long accountId;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false)
    private Instant releaseAt;

    @Column(nullable = false)
    private Instant createdAt;

    public CashHoldEntity(Long transactionId, Long accountId, String currency, BigDecimal amount,
                          Instant releaseAt, Instant createdAt) {
        this.transactionId = transactionId;
        this.accountId = accountId;
        this.currency = currency;
        this.amount = amount;
        this.releaseAt = releaseAt;
        this.createdAt = createdAt;
    }

    public boolean isActiveAt(Instant at) {
        return releaseAt.isAfter(at);
    }
}
