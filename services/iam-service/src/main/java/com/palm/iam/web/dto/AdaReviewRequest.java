package com.palm.iam.web.dto;

import jakarta.validation.constraints.Size;

/** ADA review: optional note on approval, required reason on rejection. reviewedBy is a fallback for callers without X-User. */
public record AdaReviewRequest(@Size(max = 500) String note, @Size(max = 64) String reviewedBy) {
}
