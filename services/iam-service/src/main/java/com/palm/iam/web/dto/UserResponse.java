package com.palm.iam.web.dto;

import com.palm.iam.model.Role;

import java.util.List;

/** supervisor: FA's Home Office user; partyId/partyAlias: CLIENT's party. */
public record UserResponse(String username, String displayName, List<Role> roles, boolean active,
                           String supervisor, Long partyId, String partyAlias) {
}
