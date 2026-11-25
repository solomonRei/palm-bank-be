package com.palm.iam.web.dto;

public record ImpersonationResponse(String actor, String target, boolean allowed) {
}
