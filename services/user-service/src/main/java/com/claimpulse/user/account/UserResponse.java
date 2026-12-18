package com.claimpulse.user.account;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What the API says about a user. There's no password or hash field, so neither can leak. */
public record UserResponse(UUID id, String email, String fullName, List<RoleName> roles, Instant createdAt) {

    /** Call it inside the transaction: it reads the lazy roles. */
    static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRoles().stream().map(Role::getName).sorted().toList(),
                user.getCreatedAt());
    }
}
