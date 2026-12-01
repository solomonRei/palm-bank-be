package com.palm.eligibility.persistence;

import com.palm.domain.policy.PolicyScope;
import jakarta.persistence.Column;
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

import java.math.BigDecimal;
import java.time.Instant;

/** Override of a rule parameter for one scope. {@code scopeValue} is '*' for GLOBAL. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "policy_setting")
public class PolicySettingEntity {

    public static final String ANY = "*";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String policyKey;
    @Enumerated(EnumType.STRING)
    private PolicyScope scope;
    private String scopeValue;
    @Column(name = "policy_value", precision = 19, scale = 4)
    private BigDecimal value;
    private String updatedBy;
    private Instant updatedAt;
}
