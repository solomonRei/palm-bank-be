package com.palm.domain.ach;

/** Direction of an ACH transfer, as seen from the brokerage account (Alpaca naming). */
public enum AchDirection {
    /** Deposit: bank -> brokerage account. */
    INCOMING,
    /** Withdrawal: brokerage account -> bank. */
    OUTGOING
}
