package com.palm.domain.ach;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Bank transfer instruction for an eligibility check.
 *
 * @param orderId      order being checked (excluded from duplicate search); null for a dry run
 * @param iraTaxYear   tax year of an IRA contribution; null = current year
 */
public record AchRequest(Long orderId,
                         Long accountId,
                         Long bankRelationshipId,
                         AchDirection direction,
                         BigDecimal amount,
                         String currency,
                         Integer iraTaxYear) {

    public static final String USD = "USD";

    public AchRequest {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(direction, "direction");
        currency = currency == null ? USD : currency;
    }

    public boolean isDeposit() {
        return direction == AchDirection.INCOMING;
    }

    public boolean isWithdrawal() {
        return direction == AchDirection.OUTGOING;
    }
}
