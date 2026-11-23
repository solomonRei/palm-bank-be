package com.palm.iam.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Money-movement switches of one account, set by back-office admins on top of the coded rules
 * (EligibilityService reads them before any ACH, journal or securities transfer).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "account_configuration")
public class AccountConfigurationEntity {

    @Id
    private Long accountId;

    @Column(nullable = false)
    private boolean achDepositEnabled = true;

    @Column(nullable = false)
    private boolean achWithdrawalEnabled = true;

    @Column(nullable = false)
    private boolean journalsInEnabled = true;

    @Column(nullable = false)
    private boolean journalsOutEnabled = true;

    @Column(nullable = false)
    private boolean securitiesTransferOutEnabled = true;

    @Column(nullable = false)
    private boolean thirdPartyTransfersEnabled = true;

    @Column(nullable = false)
    private boolean transfersSuspended = false;

    @Column(length = 64)
    private String updatedBy;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    public static AccountConfigurationEntity defaults(Long accountId, String updatedBy, Instant at) {
        AccountConfigurationEntity c = new AccountConfigurationEntity();
        c.setAccountId(accountId);
        c.setUpdatedBy(updatedBy);
        c.setUpdatedAt(at);
        return c;
    }
}
