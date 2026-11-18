package com.palm.service;

import com.palm.common.exceptions.ErrorCode;
import com.palm.common.exceptions.TransferException;
import com.palm.domain.TransferTemplateService;
import com.palm.domain.event.TransferEvent;
import com.palm.domain.event.TransferEventPublisher;
import com.palm.domain.event.TransferEventType;
import com.palm.domain.model.TransferRequest;
import com.palm.domain.model.TransferTemplate;
import com.palm.domain.model.request.TemplateCopyRequest;
import com.palm.domain.model.request.TemplateRequest;
import com.palm.persistence.model.TemplateEntity;
import com.palm.persistence.repository.TemplateRepository;
import com.palm.service.mappers.TemplateMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TransferTemplateServiceImpl implements TransferTemplateService {

    private final TemplateRepository templateRepository;
    private final TemplateMapper templateMapper;
    private final TransferServiceImpl transferService;
    private final TransferEventPublisher eventPublisher;
    private final Clock clock;

    @Override
    @Transactional
    public TransferTemplate createTemplate(TemplateRequest request) {
        TemplateEntity entity = new TemplateEntity();
        entity.setName(request.name());
        entity.setFromAccountId(request.fromAccountId());
        entity.setToAccountId(request.toAccountId());
        entity.setAssetCode(request.assetCode().trim().toUpperCase());
        entity.setQuantity(request.quantity());
        entity.setInstructions(new ArrayList<>(request.instructions() == null ? List.of() : request.instructions()));
        TemplateEntity saved = templateRepository.save(entity);
        eventPublisher.publish(new TransferEvent(TransferEventType.TEMPLATE_CREATED, null, null, null,
                "Template " + saved.getId() + " '" + saved.getName() + "' created", clock.instant()));
        return templateMapper.toModel(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public TransferTemplate getTemplate(Long templateId) {
        return templateMapper.toModel(load(templateId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransferTemplate> getTemplates() {
        return templateRepository.findAllByOrderByIdAsc().stream().map(templateMapper::toModel).toList();
    }

    /**
     * Prototype in action: the stored template is loaded, CLONED, and only the clone is modified
     * (receiver, optional quantity, extra instruction). The original template is never written.
     */
    @Override
    @Transactional
    public TransferRequest createTransferFromTemplate(Long templateId, TemplateCopyRequest changes) {
        TransferTemplate original = templateMapper.toModel(load(templateId));
        TransferTemplate copy = original.copy().withReceiver(changes.toAccountId());
        if (changes.quantity() != null) {
            copy.withQuantity(changes.quantity());
        }
        if (changes.additionalInstruction() != null && !changes.additionalInstruction().isBlank()) {
            copy.addInstruction(changes.additionalInstruction());
        }
        TransferRequest draft = copy.toTransferRequest(clock.instant());
        return transferService.save(draft, TransferEventType.TRANSFER_CREATED_FROM_TEMPLATE,
                "Created DRAFT transfer from template copy");
    }

    private TemplateEntity load(Long templateId) {
        return templateRepository.findById(templateId)
                .orElseThrow(() -> new TransferException(ErrorCode.TEMPLATE_NOT_FOUND, "Template " + templateId + " not found"));
    }
}
