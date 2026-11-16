package com.palm.domain.ach;

import java.time.Instant;

/** A bank return of an earlier ACH order (NACHA code R01...R29). */
public record AchReturn(Long orderId, String returnCode, Instant returnedAt) {
}
