package com.palm.portfolio.web.dto;

import com.palm.portfolio.entity.AssetStatus;
import jakarta.validation.constraints.NotNull;

public record AssetStatusRequest(@NotNull AssetStatus status) {
}
