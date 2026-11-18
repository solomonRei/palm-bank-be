package com.palm.service.source;

import com.palm.domain.model.TransferRequest;
import com.palm.domain.port.TransferHistoryPort;
import com.palm.persistence.repository.TransferRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/** Adapts {@link TransferRepository} queries to the domain {@link TransferHistoryPort}. */
@Component
@RequiredArgsConstructor
public class TransferHistoryAdapter implements TransferHistoryPort {

    private final TransferRepository transferRepository;

    @Override
    public BigDecimal executedOutgoingSince(Long accountId, String assetCode, Instant since) {
        return transferRepository.sumExecutedOutgoingSince(accountId, assetCode, since);
    }

    @Override
    public Optional<Long> findExecutedDuplicate(TransferRequest request, Instant since) {
        return transferRepository.findExecutedDuplicates(request.getFromAccountId(), request.getToAccountId(),
                request.getAssetCode(), request.getQuantity(), since, request.getId()).stream().findFirst();
    }
}
