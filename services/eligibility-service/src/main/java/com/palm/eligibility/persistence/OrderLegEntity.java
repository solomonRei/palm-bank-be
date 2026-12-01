package com.palm.eligibility.persistence;

import com.palm.domain.order.OrderType;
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

import java.math.BigDecimal;

/**
 * One transaction of an order: a single asset moving between the order's accounts. A journal may move several
 * assets at once (shares and cash together); EsPortfolio executes all legs of an order atomically and reports
 * each one as its own ledger transaction ({@link #legRef}).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "order_leg")
public class OrderLegEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long orderId;
    private int legNo;
    /** Ledger reference: the order reference for a single-leg order, ORD-{id}-{n} otherwise. */
    private String legRef;
    @Enumerated(EnumType.STRING)
    private OrderType orderType;
    private String assetCode;
    @Column(precision = 19, scale = 4)
    private BigDecimal quantity;

    private String lastDecision;
    @Column(columnDefinition = "TEXT")
    private String lastResult;

    private Long transactionId;
    private String transactionStatus;
    private String reasonCode;
    private String reason;

    @Version
    private long version;

    public OrderLegEntity(Long orderId, int legNo, String legRef, OrderType orderType, String assetCode,
                          BigDecimal quantity) {
        this.orderId = orderId;
        this.legNo = legNo;
        this.legRef = legRef;
        this.orderType = orderType;
        this.assetCode = assetCode;
        this.quantity = quantity;
    }
}
