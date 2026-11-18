package com.palm.service.workflow;

import com.palm.domain.model.Asset;
import com.palm.domain.model.TransferRequest;
import com.palm.persistence.model.AccountEntity;
import com.palm.persistence.model.AssetEntity;
import com.palm.persistence.model.PositionEntity;

/**
 * Locked, managed entities needed to settle one transfer inside a single transaction.
 *
 * @param receiverPosition null when the receiver does not hold the asset yet
 */
public record SettlementContext(TransferRequest request,
                                Asset asset,
                                AssetEntity assetEntity,
                                PositionEntity senderPosition,
                                AccountEntity receiver,
                                PositionEntity receiverPosition) {

    PositionEntity receiverPositionOrCreate() {
        return receiverPosition != null ? receiverPosition : receiver.addPosition(assetEntity, java.math.BigDecimal.ZERO);
    }
}
