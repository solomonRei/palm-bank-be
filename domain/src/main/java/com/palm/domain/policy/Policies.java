package com.palm.domain.policy;

import com.palm.domain.port.AccountSnapshot;

import java.math.BigDecimal;

/** Port: effective value of a rule parameter for an account (null account = global). */
@FunctionalInterface
public interface Policies {

    BigDecimal value(PolicyKey key, AccountSnapshot account);

    default int intValue(PolicyKey key, AccountSnapshot account) {
        return value(key, account).intValueExact();
    }

    /** Code defaults only - the monolith and unit tests. */
    Policies DEFAULTS = (key, account) -> key.codeDefault(account == null ? null : account.type());
}
