package com.palm.domain.port;

import com.palm.domain.model.RegistrationType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Ownership data of an account (owned by the IAM service): registration type, owners,
 * restrictions, money-movement settings. The monolith has no such data and uses {@link #unknown()}.
 */
public record AccountProfile(RegistrationType registrationType,
                             List<AccountOwner> owners,
                             Set<String> restrictions,
                             LocalDate openedAt,
                             MoneyMovementSettings settings) {

    public AccountProfile {
        registrationType = registrationType == null ? RegistrationType.INDIVIDUAL : registrationType;
        owners = List.copyOf(owners);
        restrictions = Set.copyOf(restrictions);
        settings = settings == null ? MoneyMovementSettings.DEFAULTS : settings;
    }

    public AccountProfile(RegistrationType registrationType, List<AccountOwner> owners, Set<String> restrictions,
                          LocalDate openedAt) {
        this(registrationType, owners, restrictions, openedAt, MoneyMovementSettings.DEFAULTS);
    }

    public static AccountProfile unknown() {
        return new AccountProfile(RegistrationType.INDIVIDUAL, List.of(), Set.of(), null);
    }

    public Set<Long> beneficialOwnerIds() {
        return owners.stream().filter(AccountOwner::isBeneficial).map(AccountOwner::partyId).collect(Collectors.toSet());
    }

    /**
     * First-party transfer: every beneficial owner of this account also owns the receiver
     * (titles match or the receiver adds owners). Anything else is a third-party transfer.
     */
    public boolean isFirstPartyTo(AccountProfile receiver) {
        Set<Long> mine = beneficialOwnerIds();
        return !mine.isEmpty() && receiver.beneficialOwnerIds().containsAll(mine);
    }

    public Optional<AccountOwner> primaryOwner() {
        return owners.stream().filter(o -> o.role().equals("PRIMARY")).findFirst()
                .or(() -> owners.stream().filter(AccountOwner::isBeneficial).findFirst());
    }

    public Optional<AccountOwner> minor() {
        return owners.stream().filter(o -> o.role().equals("MINOR")).findFirst();
    }

    /** Age of the primary owner in whole months at {@code at}; empty for entities or unknown data. */
    public Optional<Integer> primaryOwnerAgeMonths(Instant at) {
        return primaryOwner().map(AccountOwner::dateOfBirth)
                .map(dob -> (int) Period.between(dob, at.atZone(ZoneOffset.UTC).toLocalDate()).toTotalMonths());
    }
}
