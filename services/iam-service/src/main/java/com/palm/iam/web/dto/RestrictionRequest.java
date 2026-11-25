package com.palm.iam.web.dto;

import com.palm.iam.model.RestrictionCode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RestrictionRequest(@NotNull RestrictionCode code, @Size(max = 255) String reason) {
}
