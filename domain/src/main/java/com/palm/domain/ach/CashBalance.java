package com.palm.domain.ach;

import java.math.BigDecimal;

/**
 * Cash of an account in one currency (owned by EsPortfolio).
 *
 * @param withdrawable cash minus deposit holds and pending outgoing money, never below zero
 */
public record CashBalance(String currency, BigDecimal cash, BigDecimal withdrawable, BigDecimal onHold) {

    public static CashBalance empty(String currency) {
        return new CashBalance(currency, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }
}
