package com.palm.iam.web.dto;

import com.palm.iam.model.KycStatus;
import jakarta.validation.constraints.NotNull;

public record KycRequest(@NotNull KycStatus kycStatus) {
}
