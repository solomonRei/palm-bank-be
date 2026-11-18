package com.palm.service.source;

import com.palm.domain.port.AccountDataPort;
import com.palm.domain.port.AccountSnapshot;
import com.palm.domain.port.AccountSourceMetrics;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * PATTERN: Decorator (structural).
 * <p>
 * Implements the same {@link AccountDataPort} interface, delegates every call to the wrapped
 * source and records call count, hits/misses, failures and duration. Neither the business logic
 * nor the wrapped adapter is changed.
 */
public class AccountMetricsDecorator implements AccountDataPort {

    private final AccountDataPort delegate;
    private final Clock clock;

    private final AtomicLong calls = new AtomicLong();
    private final AtomicLong found = new AtomicLong();
    private final AtomicLong notFound = new AtomicLong();
    private final AtomicLong failures = new AtomicLong();
    private final AtomicLong totalNanos = new AtomicLong();
    private final AtomicLong maxNanos = new AtomicLong();
    private final AtomicReference<Instant> lastCallAt = new AtomicReference<>();

    public AccountMetricsDecorator(AccountDataPort delegate, Clock clock) {
        this.delegate = delegate;
        this.clock = clock;
    }

    @Override
    public Optional<AccountSnapshot> findAccount(Long accountId) {
        calls.incrementAndGet();
        lastCallAt.set(clock.instant());
        long start = System.nanoTime();
        try {
            Optional<AccountSnapshot> result = delegate.findAccount(accountId);
            (result.isPresent() ? found : notFound).incrementAndGet();
            return result;
        } catch (RuntimeException e) {
            failures.incrementAndGet();
            throw e;
        } finally {
            long elapsed = System.nanoTime() - start;
            totalNanos.addAndGet(elapsed);
            maxNanos.accumulateAndGet(elapsed, Math::max);
        }
    }

    @Override
    public String sourceName() {
        return delegate.sourceName();
    }

    public AccountDataPort getDelegate() {
        return delegate;
    }

    public AccountSourceMetrics snapshot() {
        long n = calls.get();
        double avgMillis = n == 0 ? 0 : totalNanos.get() / 1_000_000.0 / n;
        return new AccountSourceMetrics(delegate.sourceName() + " (" + delegate.getClass().getSimpleName() + ")",
                n, found.get(), notFound.get(), failures.get(),
                Math.round(avgMillis * 1000) / 1000.0, Math.round(maxNanos.get() / 1000.0) / 1000.0, lastCallAt.get());
    }
}
