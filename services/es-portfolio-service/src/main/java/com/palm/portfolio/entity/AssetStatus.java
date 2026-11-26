package com.palm.portfolio.entity;

/** ACTIVE can be settled; SUSPENDED (trading halt) and RESTRICTED (Rule 144 legend) cannot. */
public enum AssetStatus {
    ACTIVE, SUSPENDED, RESTRICTED
}
