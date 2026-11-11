package com.palm.domain;

import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.model.ExecutionOutcome;
import com.palm.domain.model.TransferRequest;

/**
 * PATTERN: Facade (structural) - the simplified interface used by the API layer.
 * <p>
 * Hides the sequence: load request -> account source (Adapter + Decorator) -> chain of general
 * rules -> asset strategy -> Builder result -> status transition -> persistence -> Observer events.
 */
public interface TransferEligibilityFacade {

    EligibilityResult checkEligibility(Long transferId);

    /**
     * Simulates execution of an ELIGIBLE request: re-validates under lock and atomically changes
     * both positions and the status. Repeated calls never move the asset twice.
     *
     * @param idempotencyKey optional; repeating a completed execution with the same key returns the stored outcome
     */
    ExecutionOutcome execute(Long transferId, String idempotencyKey);

    /** Four-eyes approval of an ELIGIBLE transfer that carries the APPROVAL_REQUIRED condition. */
    TransferRequest approve(Long transferId, String approvedBy);
}
