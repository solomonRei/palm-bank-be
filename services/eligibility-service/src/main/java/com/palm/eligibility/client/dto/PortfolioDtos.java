package com.palm.eligibility.client.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Wire contracts of the EsPortfolio service (docs/microservices.md). */
public final class PortfolioDtos {

    private PortfolioDtos() {
    }

    public record Asset(String code, String type, String name, String currency, int quantityScale, String status,
                        BigDecimal lastPrice, Instant priceAsOf) {
    }

    public record Position(String assetCode, String assetType, BigDecimal quantity, BigDecimal lastPrice,
                           BigDecimal marketValue, String currency) {
    }

    public record CashHold(Long transactionId, BigDecimal amount, Instant releaseAt) {
    }

    public record CashBalance(String currency, BigDecimal cash, BigDecimal withdrawable, BigDecimal pendingIncoming,
                              BigDecimal pendingOutgoing, List<CashHold> holds) {
    }
}
