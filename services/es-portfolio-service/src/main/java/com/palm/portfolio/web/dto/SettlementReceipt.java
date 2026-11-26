package com.palm.portfolio.web.dto;

import com.palm.portfolio.entity.SettlementEntity;

import java.math.BigDecimal;
import java.time.Instant;

public record SettlementReceipt(Long settlementId, String transferRef, Long fromAccountId, Long toAccountId,
                                String assetCode, BigDecimal quantity, String category,
                                BigDecimal fromBalanceAfter, BigDecimal toBalanceAfter, Instant settledAt,
                                boolean replayed) {
    public static SettlementReceipt of(SettlementEntity s, boolean replayed) {
        return new SettlementReceipt(s.getId(), s.getTransferRef(), s.getFromAccountId(), s.getToAccountId(),
                s.getAssetCode(), s.getQuantity(), s.getCategory(), s.getFromBalanceAfter(), s.getToBalanceAfter(),
                s.getSettledAt(), replayed);
    }
}
