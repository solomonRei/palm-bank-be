package com.palm.domain;

import com.palm.domain.model.TransferRequest;
import com.palm.domain.model.TransferTemplate;
import com.palm.domain.model.request.TemplateCopyRequest;
import com.palm.domain.model.request.TemplateRequest;

import java.util.List;

public interface TransferTemplateService {

    TransferTemplate createTemplate(TemplateRequest request);

    TransferTemplate getTemplate(Long templateId);

    List<TransferTemplate> getTemplates();

    /** Copies the template (Prototype), applies the changes to the copy and stores a new DRAFT request. */
    TransferRequest createTransferFromTemplate(Long templateId, TemplateCopyRequest changes);
}
