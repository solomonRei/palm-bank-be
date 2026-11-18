package com.palm.service.workflow;

import com.palm.domain.model.AssetType;

/** Concrete creator for security transfers. */
public class SecurityWorkflowCreator extends TransferWorkflowCreator {

    @Override
    protected TransferProcessor createProcessor() {
        return new SecurityProcessor();
    }

    @Override
    public AssetType assetType() {
        return AssetType.SECURITY;
    }
}
