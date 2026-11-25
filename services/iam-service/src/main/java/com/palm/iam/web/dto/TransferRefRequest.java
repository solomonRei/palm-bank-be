package com.palm.iam.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TransferRefRequest(@NotBlank @Size(max = 64) String transferRef) {
}
