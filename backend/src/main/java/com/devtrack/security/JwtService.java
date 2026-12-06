package com.devtrack.security;

import com.devtrack.config.JwtConfig;
import com.devtrack.entity.AppUser;

import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private static final Duration TOKEN_VALIDITY =
            Duration.ofHours(24);

    private final JwtEncoder jwtEncoder;

    // Same issuer configuration used by JwtConfig.
    // Field default preserves direct unit-test construction.
    @Value("${JWT_ISSUER:http://localhost:8083}")
    private String issuer = JwtConfig.ISSUER;

    public JwtService(JwtEncoder jwtEncoder) {
        this.jwtEncoder = jwtEncoder;
    }

    public String generateToken(AppUser user) {

        if (user.getId() == null) {
            throw new IllegalArgumentException(
                    "Cannot generate token for an unsaved user");
        }

        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .issuedAt(now)
                .expiresAt(now.plus(TOKEN_VALIDITY))
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("role", user.getRole().name())
                .claim("token_type", "access")
                .build();

        Jwt token = jwtEncoder.encode(
                JwtEncoderParameters.from(claims));

        return token.getTokenValue();
    }

    public long getExpirationSeconds() {
        return TOKEN_VALIDITY.getSeconds();
    }
}
