package com.palm.portfolio.ledger;

import java.math.BigDecimal;
import java.time.Instant;

public record TransactionResponse(Long id, Long orderId, String orderRef, OrderType orderType, TransactionStatus status,
                                  Long fromAccountId, Long toAccountId, String assetCode, BigDecimal quantity,
                                  String category, Long bankRelationshipId, String bankLast4, String reasonCode,
                                  String reason, Instant expectedSettlementAt, Instant createdAt, Instant updatedAt,
                                  Instant settledAt) {

    public static TransactionResponse from(PortfolioTransactionEntity t) {
        return new TransactionResponse(t.getId(), t.getOrderId(), t.getOrderRef(), t.getOrderType(), t.getStatus(),
                t.getFromAccountId(), t.getToAccountId(), t.getAssetCode(), t.getQuantity(), t.getCategory(),
                t.getBankRelationshipId(), t.getBankLast4(), t.getReasonCode(), t.getReason(),
                t.getExpectedSettlementAt(), t.getCreatedAt(), t.getUpdatedAt(), t.getSettledAt());
    }
}
