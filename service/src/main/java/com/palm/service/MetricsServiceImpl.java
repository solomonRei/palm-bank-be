package com.palm.service;

import com.palm.domain.MetricsService;
import com.palm.domain.event.TransferStatistics;
import com.palm.domain.port.AccountSourceMetrics;
import com.palm.service.listeners.StatisticsListener;
import com.palm.service.source.AccountMetricsDecorator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MetricsServiceImpl implements MetricsService {

    private final AccountMetricsDecorator accountMetricsDecorator;
    private final StatisticsListener statisticsListener;

    @Override
    public AccountSourceMetrics accountSourceMetrics() {
        return accountMetricsDecorator.snapshot();
    }

    @Override
    public TransferStatistics transferStatistics() {
        return statisticsListener.snapshot();
    }
}
