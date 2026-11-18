package com.palm.service.mappers;

import com.palm.domain.model.Asset;
import com.palm.persistence.model.AssetEntity;
import org.springframework.stereotype.Component;

@Component
public class AssetMapper {

    public Asset toModel(AssetEntity e) {
        return new Asset(e.getCode(), e.getType(), e.getName(), e.getCurrency(), e.getQuantityScale(), e.getStatus(),
                e.getLastPrice(), e.getPriceAsOf());
    }
}
