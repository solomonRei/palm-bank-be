package com.palm.domain.port;

import java.time.Instant;

/** Snapshot of the metrics collected by the account-source decorator. */
public record AccountSourceMetrics(String source,
                                   long calls,
                                   long found,
                                   long notFound,
                                   long failures,
                                   double averageMillis,
                                   double maxMillis,
                                   Instant lastCallAt) {
}
