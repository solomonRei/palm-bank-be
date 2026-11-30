package com.palm.eligibility.adapter;

import com.palm.domain.ach.AchDirection;
import com.palm.domain.ach.AchHistoryPort;
import com.palm.domain.ach.AchRequest;
import com.palm.domain.ach.AchReturn;
import com.palm.domain.order.OrderType;
import com.palm.eligibility.persistence.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/** ACH history from this service's order book. */
@Component
@RequiredArgsConstructor
public class AchHistoryAdapter implements AchHistoryPort {

    private final OrderRepository repository;

    @Override
    public BigDecimal submittedSince(Long accountId, AchDirection direction, Instant since) {
        return repository.sumAchSince(accountId, OrderType.achOf(direction), since, OrderRepository.COUNTING);
    }

    @Override
    public Optional<AchReturn> lastReturnSince(Long accountId, Instant since) {
        return repository.findAchReturnsSince(accountId, since).stream().findFirst()
                .map(o -> new AchReturn(o.getId(), o.getReasonCode(), o.getUpdatedAt()));
    }

    @Override
    public Optional<Long> findDuplicate(AchRequest request, Instant since) {
        return repository.findAchDuplicates(request.accountId(), OrderType.achOf(request.direction()),
                request.bankRelationshipId(), request.amount(), since, request.orderId(), OrderRepository.COUNTING)
                .stream().findFirst();
    }
}
