package com.palm.service.mappers;

import com.palm.domain.model.TransferTemplate;
import com.palm.persistence.model.TemplateEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;

@Component
public class TemplateMapper {

    public TransferTemplate toModel(TemplateEntity e) {
        return new TransferTemplate(e.getId(), e.getName(), e.getFromAccountId(), e.getToAccountId(),
                e.getAssetCode(), e.getQuantity(), new ArrayList<>(e.getInstructions()));
    }
}
