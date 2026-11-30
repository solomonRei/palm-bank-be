package com.palm.portfolio.rebalance;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Target allocation with tolerance bands (5/25 rule by default). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "model_portfolio")
public class ModelPortfolioEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64, unique = true)
    private String name;

    @Column(nullable = false, precision = 7, scale = 4)
    private BigDecimal cashTargetPct;

    @Column(nullable = false, precision = 7, scale = 4)
    private BigDecimal absoluteBandPp;

    @Column(nullable = false, precision = 7, scale = 4)
    private BigDecimal relativeBandPct;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal minTradeNotional;

    @Column(nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "model", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("assetCode")
    private List<ModelAllocationEntity> allocations = new ArrayList<>();
}
