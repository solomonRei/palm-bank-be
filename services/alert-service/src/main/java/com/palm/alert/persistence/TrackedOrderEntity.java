package com.palm.alert.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/** An order followed for the SLA check, fed by OrderStatusChanged events. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "tracked_order")
public class TrackedOrderEntity {
    @Id
    private String orderRef;
    private Long orderId;
    private String orderType;
    private String status;
    private Long fromAccountId;
    private Long toAccountId;
    private String assetCode;
    @Column(precision = 19, scale = 4)
    private BigDecimal quantity;
    private Instant queuedAt;
    private Instant lastStatusAt;
    private boolean terminal;
    private boolean delayAlerted;
}
