package com.palm.iam.web.dto;

/** The money-movement switches embedded in {@link AccountInfo} (no audit fields). */
public record AccountConfigurationInfo(boolean achDepositEnabled, boolean achWithdrawalEnabled,
                                       boolean journalsInEnabled, boolean journalsOutEnabled,
                                       boolean securitiesTransferOutEnabled, boolean thirdPartyTransfersEnabled,
                                       boolean transfersSuspended) {

    public static AccountConfigurationInfo defaults() {
        return new AccountConfigurationInfo(true, true, true, true, true, true, false);
    }
}
