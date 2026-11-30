package com.palm.portfolio.rebalance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "model_allocation")
public class ModelAllocationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "model_portfolio_id")
    private ModelPortfolioEntity model;

    @Column(nullable = false, length = 32)
    private String assetCode;

    @Column(nullable = false, precision = 7, scale = 4)
    private BigDecimal targetPct;

    public ModelAllocationEntity(ModelPortfolioEntity model, String assetCode, BigDecimal targetPct) {
        this.model = model;
        this.assetCode = assetCode;
        this.targetPct = targetPct;
    }
}
