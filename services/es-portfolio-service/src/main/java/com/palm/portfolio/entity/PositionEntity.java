package com.palm.portfolio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "account_position")
public class PositionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long accountId;

    @Column(nullable = false, length = 32)
    private String assetCode;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    @Version
    private long version;

    public PositionEntity(Long accountId, String assetCode, BigDecimal quantity) {
        this.accountId = accountId;
        this.assetCode = assetCode;
        this.quantity = quantity;
    }

    public boolean covers(BigDecimal amount) {
        return quantity.compareTo(amount) >= 0;
    }

    public void debit(BigDecimal amount) {
        if (!covers(amount)) {
            throw new IllegalStateException("Debit would make position negative");
        }
        quantity = quantity.subtract(amount);
    }

    public void credit(BigDecimal amount) {
        quantity = quantity.add(amount);
    }
}
