package com.palm.domain.ach;

import java.util.Optional;

/** Port: linked bank accounts (IAM). */
public interface BankRelationshipPort {

    Optional<BankRelationshipSnapshot> find(Long bankRelationshipId);
}
