package com.palm.service.workflow;

import com.palm.domain.model.AssetType;

/** Concrete creator for money transfers. */
public class CashWorkflowCreator extends TransferWorkflowCreator {

    @Override
    protected TransferProcessor createProcessor() {
        return new CashProcessor();
    }

    @Override
    public AssetType assetType() {
        return AssetType.CASH;
    }
}
