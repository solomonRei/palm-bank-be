package com.palm.persistence.model;

import com.palm.domain.model.Decision;
import com.palm.domain.model.TransferStatus;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "transfer_request")
public class TransferEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long fromAccountId;

    @Column(nullable = false)
    private Long toAccountId;

    @Column(nullable = false, length = 32)
    private String assetCode;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private TransferStatus status;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    private Long templateId;

    @Column(nullable = false, length = 64)
    private String createdBy;

    @Column(nullable = false)
    private boolean approvalRequired;

    @Column(length = 64)
    private String approvedBy;

    private Instant approvedAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "transfer_instruction", joinColumns = @JoinColumn(name = "transfer_id"))
    @OrderColumn(name = "idx")
    @Column(name = "instruction", length = 255)
    private List<String> instructions = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private Decision lastDecision;

    private Instant lastCheckedAt;

    @Column(length = 32)
    private String rulesVersion;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "transfer_reason", joinColumns = @JoinColumn(name = "transfer_id"))
    @OrderColumn(name = "idx")
    private List<ReasonEmbeddable> lastReasons = new ArrayList<>();

    private Instant executedAt;

    @Column(length = 64)
    private String executionKey;

    @Column(length = 255)
    private String settlementNote;

    @Version
    private long version;
}
