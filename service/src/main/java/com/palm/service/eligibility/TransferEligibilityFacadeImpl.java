package com.palm.service.eligibility;

import com.palm.common.exceptions.ErrorCode;
import com.palm.common.exceptions.TransferException;
import com.palm.domain.TransferEligibilityFacade;
import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.event.TransferEvent;
import com.palm.domain.event.TransferEventPublisher;
import com.palm.domain.event.TransferEventType;
import com.palm.domain.model.ExecutionOutcome;
import com.palm.domain.model.TransferRequest;
import com.palm.domain.model.TransferStatus;
import com.palm.domain.port.AccountDataPort;
import com.palm.persistence.model.TransferEntity;
import com.palm.persistence.repository.TransferRepository;
import com.palm.service.mappers.TransferMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/**
 * PATTERN: Facade (structural).
 * <p>
 * One public method per use case for the API layer. Internally coordinates: transfer repository,
 * account data port (Adapter wrapped by the metrics Decorator), evaluator (Chain + Strategy +
 * Builder), status transition, persistence and event publication (Observer).
 */
@Service
@RequiredArgsConstructor
public class TransferEligibilityFacadeImpl implements TransferEligibilityFacade {

    private final TransferRepository transferRepository;
    private final TransferMapper transferMapper;
    private final AccountDataPort accountDataPort; // primary bean = AccountMetricsDecorator(adapter)
    private final EligibilityEvaluator evaluator;
    private final TransferEventPublisher eventPublisher;
    private final TransferExecutionService executionService;
    private final Clock clock;

    @Override
    @Transactional
    public EligibilityResult checkEligibility(Long transferId) {
        TransferEntity entity = transferRepository.findForUpdate(transferId)
                .orElseThrow(() -> new TransferException(ErrorCode.TRANSFER_NOT_FOUND, "Transfer " + transferId + " not found"));
        if (entity.getStatus() == TransferStatus.COMPLETED) {
            throw new TransferException(ErrorCode.ILLEGAL_STATUS_TRANSITION,
                    "Transfer " + transferId + " is COMPLETED and cannot be re-checked");
        }
        TransferRequest transfer = transferMapper.toModel(entity);

        EligibilityResult result = evaluator.evaluate(transfer, accountDataPort);

        transfer.applyEligibility(result);
        transferMapper.copyState(transfer, entity);
        eventPublisher.publish(new TransferEvent(TransferEventType.ELIGIBILITY_CHECKED, transferId,
                result.getAssetType().orElse(null), result.getDecision(),
                describe(result), clock.instant()));
        return result;
    }

    @Override
    public ExecutionOutcome execute(Long transferId, String idempotencyKey) {
        return executionService.execute(transferId, idempotencyKey);
    }

    @Override
    @Transactional
    public TransferRequest approve(Long transferId, String approvedBy) {
        TransferEntity entity = transferRepository.findForUpdate(transferId)
                .orElseThrow(() -> new TransferException(ErrorCode.TRANSFER_NOT_FOUND, "Transfer " + transferId + " not found"));
        TransferRequest transfer = transferMapper.toModel(entity);
        transfer.approve(approvedBy.trim(), clock.instant());
        transferMapper.copyState(transfer, entity);
        eventPublisher.publish(new TransferEvent(TransferEventType.TRANSFER_APPROVED, transferId, null, null,
                "Approved by " + transfer.getApprovedBy() + " (created by " + transfer.getCreatedBy() + ")",
                clock.instant()));
        return transfer;
    }

    private static String describe(EligibilityResult result) {
        String base = result.getDecision() + " (rules " + result.getRulesVersion() + ", "
                + result.getCheckedRules().size() + " rules checked";
        if (result.isEligible()) {
            return base + ")" + (result.isApprovalRequired() ? ", approval by a second operator required" : "");
        }
        return base + "): " + String.join("; ", result.getReasons().stream()
                .map(r -> r.code() + " - " + r.message()).toList());
    }
}
