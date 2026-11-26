package com.palm.portfolio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/** One executed movement. {@code transferRef} is unique: it is the idempotency key of a settlement. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "settlement")
public class SettlementEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String transferRef;

    @Column(nullable = false)
    private Long fromAccountId;

    @Column(nullable = false)
    private Long toAccountId;

    @Column(nullable = false, length = 32)
    private String assetCode;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    @Column(nullable = false, length = 32)
    private String category;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal fromBalanceAfter;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal toBalanceAfter;

    @Column(nullable = false)
    private Instant settledAt;
}
