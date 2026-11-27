package com.palm.portfolio.ledger;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Cash of one currency. {@code withdrawable = cash − active holds} (never below 0). Money of ACH withdrawals in
 * clearing is already reserved out of {@code cash} and shown as {@code pendingOutgoing}; ACH deposits in clearing
 * are {@code pendingIncoming} and not in {@code cash} yet.
 */
public record CashBalanceResponse(String currency, BigDecimal cash, BigDecimal withdrawable,
                                  BigDecimal pendingIncoming, BigDecimal pendingOutgoing, List<Hold> holds) {

    public record Hold(Long transactionId, BigDecimal amount, Instant releaseAt) {
    }
}
