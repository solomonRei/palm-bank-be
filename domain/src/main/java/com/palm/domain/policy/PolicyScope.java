package com.palm.domain.policy;

/** Override levels, from the most specific; the first level that has a value wins, then the code default. */
public enum PolicyScope {
    ACCOUNT,
    REGISTRATION_TYPE,
    ACCOUNT_TYPE,
    GLOBAL
}
