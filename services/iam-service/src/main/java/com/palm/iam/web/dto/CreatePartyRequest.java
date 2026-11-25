package com.palm.iam.web.dto;

import com.palm.iam.model.KycStatus;
import com.palm.iam.model.PartyType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CreatePartyRequest(@NotBlank @Size(max = 64) String alias,
                                 @NotNull PartyType partyType,
                                 @Past LocalDate dateOfBirth,
                                 KycStatus kycStatus) {
}
