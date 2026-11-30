package com.palm.portfolio.rebalance;

import com.palm.messaging.contract.Contracts.RebalanceEvaluated;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Request and response bodies of the rebalancing API. */
public final class RebalanceDtos {

    private RebalanceDtos() {
    }

    public record Allocation(@NotBlank String assetCode,
                             @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("100") BigDecimal targetPct) {
    }

    /** Bands and min notional are optional: 5 pp / 25 % / 1 by default. */
    public record ModelRequest(@NotBlank @Size(max = 64) String name,
                               @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal cashTargetPct,
                               @DecimalMin(value = "0", inclusive = false) BigDecimal absoluteBandPp,
                               @DecimalMin(value = "0", inclusive = false) BigDecimal relativeBandPct,
                               @DecimalMin("0") BigDecimal minTradeNotional,
                               @NotEmpty List<@Valid Allocation> allocations) {
    }

    public record ModelResponse(Long id, String name, BigDecimal cashTargetPct, BigDecimal absoluteBandPp,
                                BigDecimal relativeBandPct, BigDecimal minTradeNotional, List<Allocation> allocations) {
    }

    public record AssignModelRequest(@NotNull Long modelId) {
    }

    public record AccountModelResponse(Long accountId, Long modelId, String modelName, Instant assignedAt) {
    }

    public record DriftResponse(Long accountId, Long modelId, String modelName, BigDecimal totalValue, BigDecimal cash,
                                BigDecimal cashPct, BigDecimal cashTargetPct, boolean rebalanceRequired,
                                BigDecimal maxAbsoluteDriftPp, List<DriftCalculator.Row> drifts, Instant evaluatedAt) {
    }

    public record ProposalResponse(Long accountId, Long modelId, String modelName, boolean rebalanceRequired,
                                   BigDecimal totalValue, BigDecimal cashBefore, BigDecimal cashBuffer,
                                   BigDecimal cashAfter, List<DriftCalculator.Trade> trades,
                                   List<DriftCalculator.Skipped> skipped) {
    }

    public record ExecutionResponse(String batchRef, Long accountId, Long modelId, List<DriftCalculator.Trade> trades,
                                    List<DriftCalculator.Skipped> skipped, DriftResponse driftAfter, Instant executedAt) {
    }

    public record EvaluationResponse(Long id, Long accountId, Long modelId, String modelName, String trigger,
                                     boolean rebalanceRequired, BigDecimal maxAbsoluteDriftPp, BigDecimal totalValue,
                                     List<RebalanceEvaluated.Drift> drifts,
                                     List<RebalanceEvaluated.ProposedTrade> proposal, Instant evaluatedAt) {
    }
}
