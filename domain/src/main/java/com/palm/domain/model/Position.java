package com.palm.domain.model;

import lombok.Value;

import java.math.BigDecimal;

/** Available quantity of one asset on an account. */
@Value
public class Position {
    String assetCode;
    AssetType assetType;
    BigDecimal quantity;
}
