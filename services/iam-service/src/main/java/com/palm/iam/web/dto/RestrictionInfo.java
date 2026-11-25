package com.palm.iam.web.dto;

import com.palm.iam.model.RestrictionCode;

import java.time.Instant;

public record RestrictionInfo(RestrictionCode code, String reason, Instant since) {
}
