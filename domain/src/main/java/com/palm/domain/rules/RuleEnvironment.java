package com.palm.domain.rules;

import com.palm.domain.policy.Policies;
import com.palm.domain.port.AccountDataPort;
import com.palm.domain.port.AssetCatalog;
import com.palm.domain.port.AuthorizationPort;
import com.palm.domain.port.TransferHistoryPort;

import java.util.Objects;

/** The ports a rule chain reads from, grouped so contexts do not grow telescoping constructors. */
public record RuleEnvironment(AccountDataPort accounts,
                              AssetCatalog assets,
                              TransferHistoryPort history,
                              AuthorizationPort authorizations,
                              Policies policies) {

    public RuleEnvironment {
        Objects.requireNonNull(accounts, "accounts");
        Objects.requireNonNull(assets, "assets");
        Objects.requireNonNull(history, "history");
        authorizations = authorizations == null ? AuthorizationPort.NONE : authorizations;
        policies = policies == null ? Policies.DEFAULTS : policies;
    }
}
