package com.srikar.claims.web.dto;

import com.srikar.claims.domain.Role;
import com.srikar.claims.domain.User;

public record UserResponse(Long id, String username, String fullName, String email, Role role, boolean active) {

    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getUsername(), u.getFullName(), u.getEmail(), u.getRole(), u.isActive());
    }
}
