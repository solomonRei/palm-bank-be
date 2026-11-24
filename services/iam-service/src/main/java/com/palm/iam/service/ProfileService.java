package com.palm.iam.service;

import com.palm.iam.entity.PartyEntity;
import com.palm.iam.entity.PartyProfileEntity;
import com.palm.iam.repository.PartyProfileRepository;
import com.palm.iam.web.dto.ProfilePatchRequest;
import com.palm.iam.web.dto.ProfileResponse;
import com.palm.messaging.Topology;
import com.palm.messaging.contract.Contracts.ProfileChanged;
import com.palm.messaging.outbox.OutboxWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Client profile. A change of contact data (email, phone, address) or of alert preferences is security
 * relevant — it publishes {@code ProfileChanged} through the outbox, in the same transaction.
 */
@Service
@RequiredArgsConstructor
public class ProfileService {

    private final PartyProfileRepository profiles;
    private final PartyService partyService;
    private final IamMapper mapper;
    private final OutboxWriter outbox;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ProfileResponse get(Long partyId) {
        PartyEntity party = partyService.load(partyId);
        return mapper.toResponse(profiles.findById(partyId).orElseGet(() -> blank(party)));
    }

    /** Full name used for first-party checks: "givenName familyName", or the alias when there is no profile. */
    @Transactional(readOnly = true)
    public String fullName(PartyEntity party) {
        return profiles.findById(party.getId()).map(PartyProfileEntity::fullName).orElse(party.getAlias());
    }

    @Transactional
    public ProfileResponse patch(Long partyId, ProfilePatchRequest req) {
        PartyEntity party = partyService.load(partyId);
        PartyProfileEntity p = profiles.findById(partyId).orElseGet(() -> blank(party));
        List<String> contactChanges = new ArrayList<>();
        List<String> otherChanges = new ArrayList<>();

        set(req.givenName(), p::getGivenName, p::setGivenName, "givenName", otherChanges);
        set(req.familyName(), p::getFamilyName, p::setFamilyName, "familyName", otherChanges);
        set(req.email(), p::getEmail, p::setEmail, "email", contactChanges);
        set(req.phone(), p::getPhone, p::setPhone, "phone", contactChanges);
        if (req.address() != null) {
            ProfilePatchRequest.AddressPatch a = req.address();
            List<String> addr = new ArrayList<>();
            set(a.street(), p::getStreet, p::setStreet, "street", addr);
            set(a.city(), p::getCity, p::setCity, "city", addr);
            set(a.state(), p::getState, p::setState, "state", addr);
            set(a.postalCode(), p::getPostalCode, p::setPostalCode, "postalCode", addr);
            set(a.country(), p::getCountry, p::setCountry, "country", addr);
            if (!addr.isEmpty()) {
                contactChanges.add("address");
            }
        }
        set(req.citizenship(), p::getCitizenship, p::setCitizenship, "citizenship", otherChanges);
        set(req.taxResidency(), p::getTaxResidency, p::setTaxResidency, "taxResidency", otherChanges);
        set(req.employmentStatus(), p::getEmploymentStatus, p::setEmploymentStatus, "employmentStatus", otherChanges);
        set(req.riskTolerance(), p::getRiskTolerance, p::setRiskTolerance, "riskTolerance", otherChanges);
        set(req.investmentObjective(), p::getInvestmentObjective, p::setInvestmentObjective, "investmentObjective", otherChanges);
        if (req.notificationPreferences() != null) {
            var np = req.notificationPreferences();
            boolean changed = false;
            if (np.channels() != null && !np.channels().equals(p.getNotificationChannels())) {
                p.setNotificationChannels(new ArrayList<>(np.channels().stream().distinct().toList()));
                changed = true;
            }
            if (np.mutedAlertTypes() != null && !np.mutedAlertTypes().equals(p.getMutedAlertTypes())) {
                p.setMutedAlertTypes(new ArrayList<>(np.mutedAlertTypes().stream().distinct().toList()));
                changed = true;
            }
            if (changed) {
                contactChanges.add("notificationPreferences");
            }
        }
        if (contactChanges.isEmpty() && otherChanges.isEmpty()) {
            return mapper.toResponse(p);
        }
        Instant now = clock.instant();
        p.setUpdatedAt(now);
        PartyProfileEntity saved = profiles.save(p);
        if (!contactChanges.isEmpty()) {
            outbox.enqueue(Topology.EVENTS, Topology.RK_PROFILE_CHANGED, ProfileChanged.TYPE, "party-" + partyId,
                    new ProfileChanged(partyId, List.copyOf(contactChanges), now));
        }
        return mapper.toResponse(saved);
    }

    private PartyProfileEntity blank(PartyEntity party) {
        PartyProfileEntity p = new PartyProfileEntity();
        p.setPartyId(party.getId());
        p.setGivenName(party.getAlias());
        p.setFamilyName("");
        p.setUpdatedAt(clock.instant());
        return p;
    }

    private static void set(String value, Supplier<String> getter, Consumer<String> setter, String field,
                            List<String> changes) {
        if (value == null) {
            return;
        }
        String v = value.trim();
        if (!Objects.equals(getter.get(), v)) {
            setter.accept(v);
            changes.add(field);
        }
    }
}
