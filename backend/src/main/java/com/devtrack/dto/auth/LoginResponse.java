
package com.devtrack.dto.auth;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        Long userId,
        String fullName,
        String email,
        String role) {
}
