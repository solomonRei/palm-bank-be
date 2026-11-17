package com.palm.persistence.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Available quantity of one asset on one account. Quantities: NUMERIC(19,4), never float/double. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "account_position")
public class PositionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id")
    private AccountEntity account;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "asset_code")
    private AssetEntity asset;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    /** Optimistic locking: a lost update on a position is impossible. */
    @Version
    private long version;

    public void debit(BigDecimal amount) {
        if (quantity.compareTo(amount) < 0) {
            throw new IllegalStateException("Insufficient quantity on position " + id);
        }
        quantity = quantity.subtract(amount);
    }

    public void credit(BigDecimal amount) {
        quantity = quantity.add(amount);
    }
}
