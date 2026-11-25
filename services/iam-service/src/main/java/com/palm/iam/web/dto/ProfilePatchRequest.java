package com.palm.iam.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Partial update: {@code null} means "leave as is"; inside {@code address} too. */
public record ProfilePatchRequest(
        @Size(min = 1, max = 128) String givenName,
        @Size(max = 128) String familyName,
        @Email @Size(max = 255) String email,
        @Pattern(regexp = "\\+?[0-9][0-9 ()-]{6,30}", message = "must be a phone number") String phone,
        @Valid AddressPatch address,
        @Pattern(regexp = "[A-Z]{3}", message = "must be an ISO 3166 alpha-3 code") String citizenship,
        @Pattern(regexp = "[A-Z]{3}", message = "must be an ISO 3166 alpha-3 code") String taxResidency,
        @Pattern(regexp = "EMPLOYED|SELF_EMPLOYED|UNEMPLOYED|RETIRED|STUDENT") String employmentStatus,
        @Pattern(regexp = "LOW|MEDIUM|HIGH") String riskTolerance,
        @Pattern(regexp = "CAPITAL_PRESERVATION|INCOME|GROWTH|SPECULATION") String investmentObjective,
        @Valid NotificationPreferencesPatch notificationPreferences) {

    public record AddressPatch(@Size(max = 255) String street, @Size(max = 128) String city,
                               @Size(max = 64) String state, @Size(max = 16) String postalCode,
                               @Pattern(regexp = "[A-Z]{3}", message = "must be an ISO 3166 alpha-3 code") String country) {
    }

    public record NotificationPreferencesPatch(
            List<@Pattern(regexp = "EMAIL|SMS|PUSH", message = "must be EMAIL, SMS or PUSH") String> channels,
            List<@Pattern(regexp = "[A-Z_]{2,64}") String> mutedAlertTypes) {
    }
}
