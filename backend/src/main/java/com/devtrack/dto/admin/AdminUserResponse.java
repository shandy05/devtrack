
package com.devtrack.dto.admin;

public record AdminUserResponse(
        Long id,
        String fullName,
        String email,
        String role,
        boolean enabled) {
}
