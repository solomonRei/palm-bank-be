package com.palm.service.workflow;

import com.palm.domain.model.AssetType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Chooses the concrete creator for an asset type (the creators themselves decide the product). */
public class WorkflowCreatorRegistry {

    private final Map<AssetType, TransferWorkflowCreator> creators = new EnumMap<>(AssetType.class);

    public WorkflowCreatorRegistry(List<TransferWorkflowCreator> available) {
        available.forEach(c -> creators.put(c.assetType(), c));
    }

    public TransferWorkflowCreator forType(AssetType type) {
        TransferWorkflowCreator creator = creators.get(type);
        if (creator == null) {
            throw new IllegalArgumentException("No workflow creator for " + type);
        }
        return creator;
    }
}
