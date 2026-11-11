package com.palm.domain.port;

import java.time.Instant;
import java.util.List;

/** Authorizations on file for an account (owned by IAM). */
public interface AuthorizationPort {

    /** Authorizations of the account that are ACTIVE and valid at {@code at}. */
    List<TransferAuthorization> findActive(Long accountId, Instant at);

    /** Used where no document store exists (the monolith): nothing is on file. */
    AuthorizationPort NONE = (accountId, at) -> List.of();
}
