package com.palm.domain.event;

import java.util.Map;

public record TransferStatistics(long transfersCreated,
                                 long eligibilityChecks,
                                 long eligible,
                                 long ineligible,
                                 long approved,
                                 long executed,
                                 long executionRejected,
                                 Map<String, Long> checksByAssetType) {
}
