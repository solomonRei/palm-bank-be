package com.palm.iam.web.dto;

import com.palm.iam.model.AccountStatus;
import jakarta.validation.constraints.NotNull;

public record StatusRequest(@NotNull AccountStatus status) {
}
