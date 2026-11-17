package com.palm.service.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.palm.domain.port.AccountDataPort;
import com.palm.service.source.AccountMetricsDecorator;
import com.palm.service.source.DatabaseAccountAdapter;
import com.palm.service.source.DemoExternalAccountAdapter;
import com.palm.service.source.external.DemoExternalAccountFeed;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.time.Clock;

/**
 * Wires Adapter + Decorator: chooses the concrete adapter with {@code app.account-source}
 * (or the {@code demo-external} profile) and wraps it with {@link AccountMetricsDecorator}.
 * The decorated port is the primary {@link AccountDataPort} used by the facade.
 */
@Slf4j
@Configuration
public class AccountSourceConfig {

    public static final String DEMO_FEED = "/demo-external-accounts.json";

    @Bean
    @Primary
    public AccountMetricsDecorator accountDataPort(@Value("${app.account-source:database}") String source,
                                                   DatabaseAccountAdapter databaseAdapter,
                                                   Clock clock) {
        AccountDataPort adapter = switch (source) {
            case "database" -> databaseAdapter;
            case "demo-external" -> new DemoExternalAccountAdapter(
                    DemoExternalAccountFeed.fromClasspath(DEMO_FEED, new ObjectMapper()));
            default -> throw new IllegalArgumentException("Unknown app.account-source: " + source);
        };
        log.info("Account data source for eligibility checks: {} wrapped by AccountMetricsDecorator", adapter.sourceName());
        return new AccountMetricsDecorator(adapter, clock);
    }
}
