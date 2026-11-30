package com.palm.portfolio.rebalance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Which model portfolio an account follows. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "account_model")
public class AccountModelEntity {

    @Id
    private Long accountId;

    @Column(name = "model_portfolio_id", nullable = false)
    private Long modelId;

    @Column(nullable = false)
    private Instant assignedAt;
}
