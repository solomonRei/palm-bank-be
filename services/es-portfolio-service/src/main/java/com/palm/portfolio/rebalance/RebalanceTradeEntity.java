package com.palm.portfolio.rebalance;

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

/** A simulated fill of a rebalancing trade at the last price. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "rebalance_trade")
public class RebalanceTradeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String batchRef;

    @Column(nullable = false)
    private Long accountId;

    @Column(name = "model_portfolio_id", nullable = false)
    private Long modelId;

    @Column(nullable = false, length = 4)
    private String side;

    @Column(nullable = false, length = 32)
    private String assetCode;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal price;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal notional;

    @Column(nullable = false)
    private Instant executedAt;
}
