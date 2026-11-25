package com.palm.iam.web.dto;

import java.time.Instant;

public record AccountConfigurationResponse(Long accountId, boolean achDepositEnabled, boolean achWithdrawalEnabled,
                                           boolean journalsInEnabled, boolean journalsOutEnabled,
                                           boolean securitiesTransferOutEnabled, boolean thirdPartyTransfersEnabled,
                                           boolean transfersSuspended, String updatedBy, Instant updatedAt) {
}
