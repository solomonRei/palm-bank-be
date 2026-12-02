package com.palm.alert.persistence;

import com.palm.alert.model.AlertStatus;
import com.palm.alert.model.AlertType;
import com.palm.alert.model.Severity;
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

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "alert")
public class AlertEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    private AlertType type;
    @Enumerated(EnumType.STRING)
    private Severity severity;
    @Enumerated(EnumType.STRING)
    private AlertStatus status;
    private Long accountId;
    private Long partyId;
    private String orderRef;
    private String title;
    private String message;
    private String dedupKey;
    private String sourceEventId;
    private Instant createdAt;
    private String acknowledgedBy;
    private Instant acknowledgedAt;
    private Instant resolvedAt;
    @Version
    private long version;
}
