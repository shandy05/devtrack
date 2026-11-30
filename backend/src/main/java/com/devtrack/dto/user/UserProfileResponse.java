
package com.devtrack.dto.user;

public record UserProfileResponse(
        Long id,
        String fullName,
        String email,
        String role,
        boolean enabled) {
}
