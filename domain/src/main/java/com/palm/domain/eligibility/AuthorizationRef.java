package com.palm.domain.eligibility;

import com.palm.domain.port.AuthorizationType;

/** The document the decision relied on (consumed at execution if it is a one-time LOA). */
public record AuthorizationRef(Long id, AuthorizationType type) {
}
