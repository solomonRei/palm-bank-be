package com.palm.domain;

import com.palm.domain.event.TransferStatistics;
import com.palm.domain.port.AccountSourceMetrics;

public interface MetricsService {

    AccountSourceMetrics accountSourceMetrics();

    TransferStatistics transferStatistics();
}
