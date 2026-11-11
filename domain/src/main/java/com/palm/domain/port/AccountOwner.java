package com.palm.domain.port;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Link between an account and a party.
 *
 * @param role        PRIMARY, JOINT, CUSTODIAN, MINOR, TRUSTEE, AUTHORIZED_SIGNER
 * @param dateOfBirth null for legal entities
 */
public record AccountOwner(Long partyId, String alias, String role, LocalDate dateOfBirth, boolean kycVerified) {

    public AccountOwner {
        Objects.requireNonNull(partyId, "partyId");
        Objects.requireNonNull(role, "role");
    }

    /** Owners whose money it is: custodians, trustees and signers act for someone else. */
    public boolean isBeneficial() {
        return role.equals("PRIMARY") || role.equals("JOINT") || role.equals("MINOR");
    }
}
