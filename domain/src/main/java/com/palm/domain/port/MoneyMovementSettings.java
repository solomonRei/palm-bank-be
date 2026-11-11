package com.palm.domain.port;

/**
 * Per-account switches for money movement (IAM "account configuration"). Rules read them as
 * entitlements: what this account may do at all, before limits and documents are looked at.
 * Defaults allow everything; a compliance officer turns individual directions off.
 */
public record MoneyMovementSettings(boolean achDepositEnabled,
                                    boolean achWithdrawalEnabled,
                                    boolean journalsInEnabled,
                                    boolean journalsOutEnabled,
                                    boolean securitiesTransferOutEnabled,
                                    boolean thirdPartyTransfersEnabled,
                                    boolean transfersSuspended) {

    public static final MoneyMovementSettings DEFAULTS =
            new MoneyMovementSettings(true, true, true, true, true, true, false);
}
