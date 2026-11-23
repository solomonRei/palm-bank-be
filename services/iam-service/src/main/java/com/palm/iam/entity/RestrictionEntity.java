package com.palm.iam.entity;

import com.palm.iam.model.RestrictionCode;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "account_restriction")
public class RestrictionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private AccountEntity account;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private RestrictionCode code;

    @Column(length = 255)
    private String reason;

    @Column(nullable = false)
    private Instant since;

    public RestrictionEntity(RestrictionCode code, String reason, Instant since) {
        this.code = code;
        this.reason = reason;
        this.since = since;
    }
}
