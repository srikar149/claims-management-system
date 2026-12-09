package com.srikar.claims.web.dto;

import com.srikar.claims.domain.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Admin-only: create a user with any role (e.g. a new adjuster). */
public record CreateUserRequest(
        @Valid @NotNull RegisterRequest account,
        @NotNull Role role) {
}
