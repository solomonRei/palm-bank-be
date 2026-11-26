package com.palm.portfolio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "asset")
public class AssetEntity {

    @Id
    @Column(length = 32)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AssetType type;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    private int quantityScale;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AssetStatus status = AssetStatus.ACTIVE;

    @Column(precision = 19, scale = 4)
    private BigDecimal lastPrice;

    private Instant priceAsOf;

    /** Official close of the previous trading day (base of {@code change}). */
    @Column(precision = 19, scale = 4)
    private BigDecimal previousClose;

    /** Official end-of-day close and its trading date (America/New_York). */
    @Column(precision = 19, scale = 4)
    private BigDecimal eodClose;

    private LocalDate eodDate;

    private Instant lastTradeAt;

    @Column(length = 16)
    private String exchange;

    public boolean isTransferable() {
        return status == AssetStatus.ACTIVE;
    }

    /** Price used for valuation: CASH is always worth 1 unit of its currency. */
    public BigDecimal effectivePrice() {
        return type == AssetType.CASH ? BigDecimal.ONE : lastPrice;
    }
}
