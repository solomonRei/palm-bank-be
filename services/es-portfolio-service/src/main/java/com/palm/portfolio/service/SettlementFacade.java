package com.palm.portfolio.service;

import com.palm.portfolio.web.dto.SettlementReceipt;
import com.palm.portfolio.web.dto.SettlementRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/**
 * Entry point for settlements outside a transaction. When two requests with the same transferRef race,
 * the loser's insert violates the unique index and its transaction rolls back; the winner's settlement
 * is then returned as a replay from a fresh transaction.
 */
@Component
@RequiredArgsConstructor
public class SettlementFacade {

    private final SettlementService settlementService;

    public SettlementReceipt settle(SettlementRequest request) {
        try {
            return settlementService.settle(request);
        } catch (DataIntegrityViolationException race) {
            return settlementService.replayAfterRace(request);
        }
    }
}
