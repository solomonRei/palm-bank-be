package com.palm.eligibility.persistence;

import com.palm.domain.order.OrderStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One status change of an order: who/what moved it (API, EsPortfolio event) and why. */
@Getter
@NoArgsConstructor
@Entity
@Table(name = "order_status_history")
public class OrderStatusHistoryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long orderId;
    @Enumerated(EnumType.STRING)
    private OrderStatus fromStatus;
    @Enumerated(EnumType.STRING)
    private OrderStatus toStatus;
    private String source;
    private String note;
    private Instant occurredAt;

    public OrderStatusHistoryEntity(Long orderId, OrderStatus fromStatus, OrderStatus toStatus, String source,
                                    String note, Instant occurredAt) {
        this.orderId = orderId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.source = source;
        this.note = note == null || note.length() <= 500 ? note : note.substring(0, 500);
        this.occurredAt = occurredAt;
    }
}
