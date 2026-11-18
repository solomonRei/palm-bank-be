package com.palm.service.workflow;

import com.palm.domain.model.AssetType;
import com.palm.domain.model.SettlementReceipt;

/**
 * PATTERN: Factory Method (creational) - the Creator.
 * <p>
 * {@link #execute(SettlementContext)} is the common workflow; it uses the product only through
 * the {@link TransferProcessor} interface. Subclasses decide which processor is created by
 * overriding the factory method {@link #createProcessor()}.
 */
public abstract class TransferWorkflowCreator {

    /** The factory method. */
    protected abstract TransferProcessor createProcessor();

    public abstract AssetType assetType();

    public final SettlementReceipt execute(SettlementContext ctx) {
        if (ctx.asset().getType() != assetType()) {
            throw new IllegalArgumentException(getClass().getSimpleName() + " cannot settle " + ctx.asset().getType());
        }
        if (!ctx.receiver().getId().equals(ctx.request().getToAccountId())
                || !ctx.senderPosition().getAccount().getId().equals(ctx.request().getFromAccountId())) {
            throw new IllegalArgumentException("Settlement context does not match the transfer request");
        }
        TransferProcessor processor = createProcessor();
        return processor.settle(ctx);
    }

    /** For demonstration and tests: which product this creator makes. */
    public final TransferProcessor newProcessor() {
        return createProcessor();
    }
}
