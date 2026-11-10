package com.palm.domain.model.request;

import com.palm.domain.model.AssetStatus;
import jakarta.validation.constraints.NotNull;

public record AssetStatusRequest(@NotNull AssetStatus status) {
}
