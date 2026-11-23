package com.palm.iam.entity;

import com.palm.iam.model.AccountStatus;
import com.palm.iam.model.AccountType;
import com.palm.iam.model.RegistrationType;
import com.palm.iam.model.RestrictionCode;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "account")
public class AccountEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 32)
    private String accountNum;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AccountType accountType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private RegistrationType registrationType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AccountStatus status;

    @Column(nullable = false, length = 3)
    private String settlementCurrency;

    @Column(nullable = false)
    private LocalDate openedAt;

    /** Username of the Financial Advisor (FA) who services the account. */
    @Column(length = 64)
    private String advisor;

    @Version
    private long version;

    @OneToMany(mappedBy = "account", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<AccountOwnerEntity> owners = new ArrayList<>();

    @OneToMany(mappedBy = "account", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<RestrictionEntity> restrictions = new ArrayList<>();

    public void addOwner(AccountOwnerEntity owner) {
        owner.setAccount(this);
        owners.add(owner);
    }

    public Optional<RestrictionEntity> findRestriction(RestrictionCode code) {
        return restrictions.stream().filter(r -> r.getCode() == code).findFirst();
    }

    public void addRestriction(RestrictionEntity restriction) {
        restriction.setAccount(this);
        restrictions.add(restriction);
    }
}
