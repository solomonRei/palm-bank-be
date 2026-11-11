package com.palm.domain.port;

import com.palm.domain.model.TransferRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/** Read access to already executed transfers, needed by rules that look at history. */
public interface TransferHistoryPort {

    /** Sum of COMPLETED outgoing transfers of the asset from the account executed at or after {@code since}. */
    BigDecimal executedOutgoingSince(Long accountId, String assetCode, Instant since);

    /** Id of a COMPLETED transfer with the same sender, receiver, asset and quantity executed after {@code since}. */
    Optional<Long> findExecutedDuplicate(TransferRequest request, Instant since);

    /**
     * IRA contributions (cash from a non-IRA account into any IRA) credited to the party since {@code since}.
     * Sources without IRA data report zero.
     */
    default BigDecimal iraContributionsSince(Long partyId, Instant since) {
        return BigDecimal.ZERO;
    }
}
