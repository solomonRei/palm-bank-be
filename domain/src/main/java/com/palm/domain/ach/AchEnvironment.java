package com.palm.domain.ach;

import com.palm.domain.policy.Policies;
import com.palm.domain.port.AccountDataPort;
import com.palm.domain.port.AuthorizationPort;
import com.palm.domain.port.TransferHistoryPort;

import java.util.Objects;

/**
 * Ports the ACH chain reads from.
 *
 * @param transfers history used for IRA contributions (journals and ACH deposits count alike)
 */
public record AchEnvironment(AccountDataPort accounts,
                             BankRelationshipPort bankRelationships,
                             CashBalancePort cash,
                             AchHistoryPort achHistory,
                             TransferHistoryPort transfers,
                             AuthorizationPort authorizations,
                             Policies policies) {

    public AchEnvironment {
        Objects.requireNonNull(accounts, "accounts");
        Objects.requireNonNull(bankRelationships, "bankRelationships");
        Objects.requireNonNull(cash, "cash");
        Objects.requireNonNull(achHistory, "achHistory");
        Objects.requireNonNull(transfers, "transfers");
        authorizations = authorizations == null ? AuthorizationPort.NONE : authorizations;
        policies = policies == null ? Policies.DEFAULTS : policies;
    }
}
