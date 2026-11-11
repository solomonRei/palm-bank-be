package com.palm.domain.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Second operator who approves a large transfer (fictional login). */
public record ApprovalRequest(@NotBlank @Size(max = 64) String approvedBy) {
}
