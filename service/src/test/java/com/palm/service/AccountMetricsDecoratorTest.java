package com.palm.service;

import com.palm.domain.model.AccountStatus;
import com.palm.domain.model.AccountType;
import com.palm.domain.port.AccountDataPort;
import com.palm.domain.port.AccountSnapshot;
import com.palm.service.source.AccountMetricsDecorator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Decorator pattern. */
class AccountMetricsDecoratorTest {

    private final AccountDataPort adapter = mock(AccountDataPort.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);
    private final AccountMetricsDecorator decorator = new AccountMetricsDecorator(adapter, clock);

    private final AccountSnapshot snapshot = new AccountSnapshot(1L, "Client-A", AccountType.CURRENT,
            AccountStatus.ACTIVE, "USD", Map.of("USD", new BigDecimal("700")));

    @Test
    void keepsTheAdapterAnswerAndCountsCalls() {
        when(adapter.findAccount(1L)).thenReturn(Optional.of(snapshot));
        when(adapter.findAccount(99L)).thenReturn(Optional.empty());
        when(adapter.sourceName()).thenReturn("database");

        assertThat(decorator.findAccount(1L)).containsSame(snapshot);
        assertThat(decorator.findAccount(1L)).containsSame(snapshot);
        assertThat(decorator.findAccount(99L)).isEmpty();

        verify(adapter, times(2)).findAccount(1L);
        var metrics = decorator.snapshot();
        assertThat(metrics.calls()).isEqualTo(3);
        assertThat(metrics.found()).isEqualTo(2);
        assertThat(metrics.notFound()).isEqualTo(1);
        assertThat(metrics.failures()).isZero();
        assertThat(metrics.lastCallAt()).isEqualTo(clock.instant());
        assertThat(metrics.source()).startsWith("database");
        assertThat(decorator.sourceName()).isEqualTo("database");
    }

    @Test
    void countsAndRethrowsFailures() {
        when(adapter.findAccount(1L)).thenThrow(new IllegalStateException("source down"));
        assertThatThrownBy(() -> decorator.findAccount(1L)).hasMessage("source down");
        assertThat(decorator.snapshot().failures()).isEqualTo(1);
        assertThat(decorator.snapshot().calls()).isEqualTo(1);
    }
}
