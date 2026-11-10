package com.palm.domain.model.request;

import com.palm.domain.model.AccountStatus;
import jakarta.validation.constraints.NotNull;

public record AccountStatusRequest(@NotNull AccountStatus status) {
}
