package com.palm.domain.port;

import java.util.Optional;

/**
 * Target interface of the Adapter and component interface of the Decorator.
 * Domain rules depend only on this port, never on a concrete data source.
 */
public interface AccountDataPort {

    Optional<AccountSnapshot> findAccount(Long accountId);

    /** Human-readable name of the source (for metrics and demo output). */
    String sourceName();
}
