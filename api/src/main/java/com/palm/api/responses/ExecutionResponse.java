package com.palm.api.responses;

import com.palm.domain.model.ExecutionOutcome;
import com.palm.domain.model.SettlementReceipt;
import com.palm.domain.model.TransferStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record ExecutionResponse(Long transferId,
                                boolean executed,
                                boolean replayed,
                                TransferStatus status,
                                Instant executedAt,
                                String settlementNote,
                                Settlement settlement,
                                EligibilityResponse revalidation) {

    public record Settlement(String processor, String note, BigDecimal senderBalanceAfter, BigDecimal receiverBalanceAfter) {
        static Settlement from(SettlementReceipt r) {
            return r == null ? null : new Settlement(r.processor(), r.note(),
                    r.senderBalanceAfter().stripTrailingZeros(), r.receiverBalanceAfter().stripTrailingZeros());
        }
    }

    public static ExecutionResponse from(ExecutionOutcome o) {
        return new ExecutionResponse(o.transfer().getId(), o.executed(), o.replayed(), o.transfer().getStatus(),
                o.transfer().getExecutedAt(), o.transfer().getSettlementNote(), Settlement.from(o.receipt()),
                o.revalidation() == null ? null : EligibilityResponse.from(o.revalidation()));
    }
}
