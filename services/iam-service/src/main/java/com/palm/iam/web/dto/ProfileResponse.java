package com.palm.iam.web.dto;

import java.time.Instant;
import java.util.List;

/** Client profile. Tax id is exposed only as its last 4 digits. */
public record ProfileResponse(Long partyId, String givenName, String familyName, String email, String phone,
                              Address address, String taxIdType, String taxIdLast4, String citizenship,
                              String taxResidency, String employmentStatus, String riskTolerance,
                              String investmentObjective, NotificationPreferences notificationPreferences,
                              Instant updatedAt) {

    public record Address(String street, String city, String state, String postalCode, String country) {
    }

    public record NotificationPreferences(List<String> channels, List<String> mutedAlertTypes) {
    }
}
