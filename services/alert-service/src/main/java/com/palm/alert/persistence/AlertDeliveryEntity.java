package com.palm.alert.persistence;

import com.palm.alert.model.Channel;
import com.palm.alert.model.DeliveryStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "alert_delivery")
public class AlertDeliveryEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long alertId;
    private Long partyId;
    @Enumerated(EnumType.STRING)
    private Channel channel;
    private String destination;
    @Enumerated(EnumType.STRING)
    private DeliveryStatus status;
    private String reason;
    private Instant sentAt;
}
