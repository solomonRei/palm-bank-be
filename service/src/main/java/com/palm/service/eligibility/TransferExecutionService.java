package com.palm.service.eligibility;

import com.palm.common.exceptions.ErrorCode;
import com.palm.common.exceptions.TransferException;
import com.palm.domain.eligibility.EligibilityResult;
import com.palm.domain.event.TransferEvent;
import com.palm.domain.event.TransferEventPublisher;
import com.palm.domain.event.TransferEventType;
import com.palm.domain.model.Asset;
import com.palm.domain.model.ExecutionOutcome;
import com.palm.domain.model.SettlementReceipt;
import com.palm.domain.model.TransferRequest;
import com.palm.domain.model.TransferStatus;
import com.palm.domain.port.AssetCatalog;
import com.palm.persistence.model.AccountEntity;
import com.palm.persistence.model.PositionEntity;
import com.palm.persistence.model.TransferEntity;
import com.palm.persistence.repository.AccountRepository;
import com.palm.persistence.repository.AssetRepository;
import com.palm.persistence.repository.PositionRepository;
import com.palm.persistence.repository.TransferRepository;
import com.palm.service.mappers.TransferMapper;
import com.palm.service.source.DatabaseAccountAdapter;
import com.palm.service.workflow.SettlementContext;
import com.palm.service.workflow.WorkflowCreatorRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Simulated settlement. Everything happens in ONE transaction:
 * <ol>
 *   <li>lock the transfer row (SELECT ... FOR UPDATE) - concurrent executions are serialised;</li>
 *   <li>COMPLETED -> idempotent replay (same key) or 409; not ELIGIBLE or not approved -> 409;</li>
 *   <li>lock both positions in a fixed order (by account id) to avoid deadlocks;</li>
 *   <li>re-validate against the database (balances may have changed since the check);</li>
 *   <li>settle through the Factory Method creator, mark COMPLETED, publish the event (audit in the same tx).</li>
 * </ol>
 * Any failure rolls back positions, status and audit together.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TransferExecutionService {

    private final TransferRepository transferRepository;
    private final PositionRepository positionRepository;
    private final AccountRepository accountRepository;
    private final AssetRepository assetRepository;
    private final AssetCatalog assetCatalog;
    private final DatabaseAccountAdapter databaseAccountAdapter;
    private final EligibilityEvaluator evaluator;
    private final WorkflowCreatorRegistry workflowCreators;
    private final TransferEventPublisher eventPublisher;
    private final TransferMapper transferMapper;
    private final Clock clock;

    @Transactional
    public ExecutionOutcome execute(Long transferId, String idempotencyKey) {
        TransferEntity entity = transferRepository.findForUpdate(transferId)
                .orElseThrow(() -> new TransferException(ErrorCode.TRANSFER_NOT_FOUND, "Transfer " + transferId + " not found"));

        if (entity.getStatus() == TransferStatus.COMPLETED) {
            if (idempotencyKey != null && idempotencyKey.equals(entity.getExecutionKey())) {
                log.info("Idempotent replay of execution for transfer {}", transferId);
                return new ExecutionOutcome(transferMapper.toModel(entity), true, true, null, null);
            }
            throw new TransferException(ErrorCode.TRANSFER_ALREADY_EXECUTED,
                    "Transfer " + transferId + " was already executed at " + entity.getExecutedAt());
        }
        if (entity.getStatus() != TransferStatus.ELIGIBLE) {
            throw new TransferException(ErrorCode.TRANSFER_NOT_ELIGIBLE,
                    "Transfer " + transferId + " is " + entity.getStatus() + "; only ELIGIBLE transfers can be executed");
        }

        if (entity.isApprovalRequired() && entity.getApprovedAt() == null) {
            throw new TransferException(ErrorCode.APPROVAL_REQUIRED, "Transfer " + transferId
                    + " requires approval by a second operator: POST /api/transfers/" + transferId + "/approve");
        }

        TransferRequest transfer = transferMapper.toModel(entity);

        // lock positions in a deterministic order (smaller account id first)
        Stream.of(transfer.getFromAccountId(), transfer.getToAccountId()).distinct().sorted()
                .forEach(accountId -> positionRepository.findForUpdate(accountId, transfer.getAssetCode()));

        EligibilityResult revalidation = evaluator.evaluate(transfer, databaseAccountAdapter);
        if (!revalidation.isEligible()) {
            transfer.applyEligibility(revalidation);
            transferMapper.copyState(transfer, entity);
            eventPublisher.publish(new TransferEvent(TransferEventType.EXECUTION_REJECTED, transferId,
                    revalidation.getAssetType().orElse(null), revalidation.getDecision(),
                    "Execution rejected on re-validation: " + revalidation.getReasons().stream()
                            .map(r -> r.code().name()).toList(), clock.instant()));
            return new ExecutionOutcome(transfer, false, false, revalidation, null);
        }

        if (revalidation.isApprovalRequired() && !transfer.isApproved()) {
            throw new TransferException(ErrorCode.APPROVAL_REQUIRED,
                    "Transfer " + transferId + " requires approval by a second operator before execution");
        }

        Asset asset = assetCatalog.findByCode(transfer.getAssetCode()).orElseThrow();
        PositionEntity senderPosition = positionRepository.findForUpdate(transfer.getFromAccountId(), transfer.getAssetCode())
                .orElseThrow();
        AccountEntity receiver = accountRepository.findWithPositionsById(transfer.getToAccountId()).orElseThrow();
        Optional<PositionEntity> receiverPosition = receiver.findPosition(transfer.getAssetCode());

        SettlementContext ctx = new SettlementContext(transfer, asset, assetRepository.getReferenceById(asset.getCode()),
                senderPosition, receiver, receiverPosition.orElse(null));
        SettlementReceipt receipt = workflowCreators.forType(asset.getType()).execute(ctx);

        String key = Objects.requireNonNullElse(idempotencyKey, "auto-" + transferId);
        transfer.markCompleted(clock.instant(), key, receipt.note());
        transferMapper.copyState(transfer, entity);
        eventPublisher.publish(new TransferEvent(TransferEventType.TRANSFER_EXECUTED, transferId, asset.getType(),
                null, receipt.note() + " via " + receipt.processor(), clock.instant()));
        return new ExecutionOutcome(transfer, true, false, revalidation, receipt);
    }
}
