package com.palm.eligibility.adapter;

import com.palm.domain.model.TransferRequest;
import com.palm.domain.port.TransferHistoryPort;
import com.palm.eligibility.persistence.OrderLegRepository;
import com.palm.eligibility.persistence.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/**
 * Journal history from this service's order book. Orders count from submission on (QUEUED,
 * PROCESSING, COMPLETED): with asynchronous execution an order in the queue already uses the limit.
 */
@Component
@RequiredArgsConstructor
public class TransferHistoryAdapter implements TransferHistoryPort {

    private final OrderRepository repository;
    private final OrderLegRepository legs;

    @Override
    public BigDecimal executedOutgoingSince(Long accountId, String assetCode, Instant since) {
        return repository.sumJournalOutgoingSince(accountId, assetCode, since, OrderRepository.COUNTING)
                .add(legs.sumExtraJournalLegsSince(accountId, assetCode, since, OrderRepository.COUNTING));
    }

    @Override
    public Optional<Long> findExecutedDuplicate(TransferRequest request, Instant since) {
        return repository.findJournalDuplicates(request.getFromAccountId(), request.getToAccountId(),
                request.getAssetCode(), request.getQuantity(), since, request.getId(), OrderRepository.COUNTING)
                .stream().findFirst();
    }

    @Override
    public BigDecimal iraContributionsSince(Long partyId, Instant since) {
        return repository.sumIraContributionsSince(partyId, since, OrderRepository.COUNTING);
    }
}
