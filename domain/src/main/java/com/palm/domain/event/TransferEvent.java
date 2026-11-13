package com.palm.domain.event;

import com.palm.domain.model.AssetType;
import com.palm.domain.model.Decision;

import java.time.Instant;

/**
 * @param transferId  may be null for template events
 * @param assetType   may be null when the asset is unknown
 * @param decision    set for eligibility events
 */
public record TransferEvent(TransferEventType type,
                            Long transferId,
                            AssetType assetType,
                            Decision decision,
                            String description,
                            Instant occurredAt) {
}
