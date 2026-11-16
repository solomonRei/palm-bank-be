package com.palm.domain.ach;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/** Port: earlier ACH orders of the account (EligibilityService order book). */
public interface AchHistoryPort {

    /** Sum of ACH orders in this direction submitted at or after {@code since} and not rejected/canceled. */
    BigDecimal submittedSince(Long accountId, AchDirection direction, Instant since);

    /** Latest bank return of the account at or after {@code since}. */
    Optional<AchReturn> lastReturnSince(Long accountId, Instant since);

    /** Another order with the same account, bank link, direction and amount submitted after {@code since}. */
    Optional<Long> findDuplicate(AchRequest request, Instant since);
}
