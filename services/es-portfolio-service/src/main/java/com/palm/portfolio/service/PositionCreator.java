package com.palm.portfolio.service;

import com.palm.portfolio.entity.PositionEntity;
import com.palm.portfolio.repository.PositionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * Creates an empty receiver position in its own transaction, so the settlement transaction can then
 * lock it with SELECT FOR UPDATE. A concurrent insert of the same position fails on the unique constraint;
 * the caller ignores that failure (this inner transaction is already rolled back) and uses the winner's row.
 */
@Component
@RequiredArgsConstructor
public class PositionCreator {

    private final PositionRepository positionRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void ensureExists(Long accountId, String assetCode) {
        if (positionRepository.findByAccountIdAndAssetCode(accountId, assetCode).isPresent()) {
            return;
        }
        positionRepository.saveAndFlush(new PositionEntity(accountId, assetCode, BigDecimal.ZERO));
    }
}
