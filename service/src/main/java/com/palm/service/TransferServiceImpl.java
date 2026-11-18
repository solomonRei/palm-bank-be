package com.palm.service;

import com.palm.common.exceptions.ErrorCode;
import com.palm.common.exceptions.TransferException;
import com.palm.domain.TransferService;
import com.palm.domain.event.TransferEvent;
import com.palm.domain.event.TransferEventPublisher;
import com.palm.domain.event.TransferEventType;
import com.palm.domain.model.TransferRequest;
import com.palm.domain.model.TransferStatus;
import com.palm.domain.model.request.TransferCreateRequest;
import com.palm.persistence.model.TransferEntity;
import com.palm.persistence.repository.TransferRepository;
import com.palm.service.mappers.TransferMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class TransferServiceImpl implements TransferService {

    private final TransferRepository transferRepository;
    private final TransferMapper transferMapper;
    private final TransferEventPublisher eventPublisher;
    private final Clock clock;

    @Override
    @Transactional
    public TransferRequest createTransfer(TransferCreateRequest request) {
        TransferRequest draft = TransferRequest.draft(request.fromAccountId(), request.toAccountId(),
                        request.assetCode().trim().toUpperCase(), request.quantity(), clock.instant())
                .toBuilder()
                .instructions(new ArrayList<>(request.instructions() == null ? List.of() : request.instructions()))
                .createdBy(request.createdBy() == null || request.createdBy().isBlank()
                        ? TransferRequest.DEFAULT_OPERATOR : request.createdBy().trim())
                .build();
        return save(draft, TransferEventType.TRANSFER_CREATED, "Created DRAFT transfer");
    }

    /** Persists a new DRAFT request and publishes the creation event (shared with template copying). */
    TransferRequest save(TransferRequest draft, TransferEventType eventType, String descriptionPrefix) {
        TransferEntity saved = transferRepository.save(transferMapper.toNewEntity(draft));
        log.info("{} {}: {} {} from {} to {}", descriptionPrefix, saved.getId(), saved.getQuantity().toPlainString(),
                saved.getAssetCode(), saved.getFromAccountId(), saved.getToAccountId());
        eventPublisher.publish(new TransferEvent(eventType, saved.getId(), null, null,
                descriptionPrefix + ": " + saved.getQuantity().stripTrailingZeros().toPlainString() + " "
                        + saved.getAssetCode() + " from account " + saved.getFromAccountId()
                        + " to account " + saved.getToAccountId()
                        + (saved.getTemplateId() != null ? " (template " + saved.getTemplateId() + ")" : "")
                        + " by " + saved.getCreatedBy(),
                clock.instant()));
        return transferMapper.toModel(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public TransferRequest getTransfer(Long transferId) {
        return transferRepository.findById(transferId).map(transferMapper::toModel)
                .orElseThrow(() -> new TransferException(ErrorCode.TRANSFER_NOT_FOUND, "Transfer " + transferId + " not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransferRequest> getHistory(TransferStatus status) {
        return transferMapper.toModel(status == null
                ? transferRepository.findAllByOrderByIdDesc()
                : transferRepository.findAllByStatusOrderByIdDesc(status));
    }
}
