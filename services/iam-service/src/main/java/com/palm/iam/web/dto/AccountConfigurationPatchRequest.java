package com.palm.iam.web.dto;


/** Only non-null switches change; the caller (X-User / X-Impersonate, else {@code updatedBy}) must be HO. */
public record AccountConfigurationPatchRequest(Boolean achDepositEnabled, Boolean achWithdrawalEnabled,
                                               Boolean journalsInEnabled, Boolean journalsOutEnabled,
                                               Boolean securitiesTransferOutEnabled,
                                               Boolean thirdPartyTransfersEnabled, Boolean transfersSuspended,
                                               String updatedBy) {
}
