
package com.devtrack.dto.auth;

public record RegisterResponse(
        Long id,
        String fullName,
        String email,
        String role) {
}
