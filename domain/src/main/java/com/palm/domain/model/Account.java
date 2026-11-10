package com.palm.domain.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;

import java.time.Instant;
import java.util.List;

@Value
@Builder
public class Account {
    Long id;
    String accountNum;
    /** Fictional owner alias, never a real name. */
    String ownerAlias;
    AccountType type;
    AccountStatus status;
    /** Currency in which the account settles money (no conversion). */
    String settlementCurrency;
    @Singular
    List<Position> positions;
    Instant createdAt;
}
