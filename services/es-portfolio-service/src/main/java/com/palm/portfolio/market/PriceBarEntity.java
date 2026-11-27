package com.palm.portfolio.market;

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
import java.time.LocalDate;

/** Daily OHLCV bar; one per (asset, trading date). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "price_bar")
public class PriceBarEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32)
    private String assetCode;

    @Column(nullable = false)
    private LocalDate barDate;

    @Column(name = "open_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal open;

    @Column(name = "high_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal high;

    @Column(name = "low_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal low;

    @Column(name = "close_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal close;

    @Column(precision = 19, scale = 4)
    private BigDecimal adjClose;

    @Column(nullable = false)
    private long volume;

    public PriceBarEntity(String assetCode, LocalDate barDate) {
        this.assetCode = assetCode;
        this.barDate = barDate;
    }
}
