package com.palm.alert.model;

/**
 * Alert catalogue. {@code security} alerts protect the client (new bank, changed contacts):
 * they are delivered even when the client muted the type.
 */
public enum AlertType {
    TRANSFER_RECEIVED(Severity.INFO, false, "Transfer received"),
    TRANSFER_SENT(Severity.INFO, false, "Transfer sent"),
    TRANSFER_REJECTED(Severity.WARNING, false, "Transfer rejected"),
    ACH_RETURNED(Severity.CRITICAL, false, "ACH transfer returned by the bank"),
    TRANSFER_DELAYED(Severity.WARNING, false, "Transfer not received in time"),
    LARGE_WITHDRAWAL(Severity.WARNING, false, "Large withdrawal requested"),
    NEW_BANK_LINKED(Severity.WARNING, true, "New bank account linked"),
    BANK_LINK_REJECTED(Severity.WARNING, false, "Bank account link rejected"),
    CONTACT_DETAILS_CHANGED(Severity.WARNING, true, "Contact details changed"),
    ACCOUNT_SETTINGS_CHANGED(Severity.INFO, false, "Account money-movement settings changed"),
    REBALANCE_REQUIRED(Severity.INFO, false, "Portfolio drifted from its model");

    private final Severity severity;
    private final boolean security;
    private final String title;

    AlertType(Severity severity, boolean security, String title) {
        this.severity = severity;
        this.security = security;
        this.title = title;
    }

    public Severity severity() {
        return severity;
    }

    /** Security alerts cannot be muted by the client. */
    public boolean isSecurity() {
        return security;
    }

    public String title() {
        return title;
    }
}
