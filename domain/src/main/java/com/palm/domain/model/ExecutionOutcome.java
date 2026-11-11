package com.palm.domain.model;

import com.palm.domain.eligibility.EligibilityResult;

/**
 * Result of a simulation run.
 *
 * @param executed     true when balances were changed by this call (or by the replayed original call)
 * @param replayed     true when the same Idempotency-Key was sent again and the stored result is returned
 * @param revalidation eligibility re-check done under lock right before settlement (null on replay)
 * @param receipt      settlement details (null when not executed)
 */
public record ExecutionOutcome(TransferRequest transfer,
                               boolean executed,
                               boolean replayed,
                               EligibilityResult revalidation,
                               SettlementReceipt receipt) {
}
