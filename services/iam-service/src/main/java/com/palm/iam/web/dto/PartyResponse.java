package com.palm.iam.web.dto;

import com.palm.iam.model.KycStatus;
import com.palm.iam.model.PartyType;

import java.time.LocalDate;

public record PartyResponse(Long id, String alias, PartyType partyType, LocalDate dateOfBirth, KycStatus kycStatus) {
}
