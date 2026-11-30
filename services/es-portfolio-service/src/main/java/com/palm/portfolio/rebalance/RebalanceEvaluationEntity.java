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

/** Stored drift check; drifts and the proposal are kept as JSON (they are read whole, never queried). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "rebalance_evaluation")
public class RebalanceEvaluationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long accountId;

    @Column(name = "model_portfolio_id", nullable = false)
    private Long modelId;

    @Column(nullable = false, length = 64)
    private String modelName;

    @Column(name = "trigger_ref", nullable = false, length = 64)
    private String trigger;

    @Column(nullable = false)
    private boolean rebalanceRequired;

    @Column(name = "max_absolute_drift_pp", nullable = false, precision = 9, scale = 4)
    private BigDecimal maxAbsoluteDriftPp;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal totalValue;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String driftsJson;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String proposalJson;

    @Column(nullable = false)
    private Instant evaluatedAt;
}
