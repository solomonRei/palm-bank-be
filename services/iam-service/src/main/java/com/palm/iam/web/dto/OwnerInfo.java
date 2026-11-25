package com.palm.iam.web.dto;

import com.palm.iam.model.KycStatus;
import com.palm.iam.model.OwnerRole;
import com.palm.iam.model.PartyType;

import java.time.LocalDate;

public record OwnerInfo(Long partyId, String alias, PartyType partyType, OwnerRole role,
                        LocalDate dateOfBirth, KycStatus kycStatus) {
}
