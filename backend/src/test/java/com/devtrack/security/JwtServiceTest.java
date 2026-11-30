
package com.devtrack.security;

import com.devtrack.config.JwtConfig;
import com.devtrack.entity.AppUser;
import com.devtrack.enums.Role;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtServiceTest {

    private JwtService jwtService;
    private JwtEncoder jwtEncoder;
    private JwtDecoder jwtDecoder;

    private final JwtConfig jwtConfig = new JwtConfig();

    @BeforeEach
    void setUp() {

        byte[] keyBytes = new byte[32];
        Arrays.fill(keyBytes, (byte) 0x5A);

        SecretKey key = new SecretKeySpec(
                keyBytes,
                "HmacSHA256");

        jwtEncoder = jwtConfig.jwtEncoder(key);
        jwtDecoder = jwtConfig.jwtDecoder(key);

        jwtService = new JwtService(jwtEncoder);
    }

    private AppUser createDeveloper() {

        AppUser user = mock(AppUser.class);

        when(user.getId()).thenReturn(1L);
        when(user.getEmail()).thenReturn(
                "developer@example.com");
        when(user.getRole()).thenReturn(
                Role.DEVELOPER);

        return user;
    }

    @Test
    void generatedTokenContainsCorrectClaims() {

        String token = jwtService.generateToken(
                createDeveloper());

        Jwt jwt = jwtDecoder.decode(token);

        assertEquals("1", jwt.getSubject());

        assertEquals(
                "developer@example.com",
                jwt.getClaimAsString("email"));

        assertEquals(
                "DEVELOPER",
                jwt.getClaimAsString("role"));

        assertEquals(
                "access",
                jwt.getClaimAsString("token_type"));

        assertEquals(
                JwtConfig.ISSUER,
                jwt.getIssuer().toString());
    }

    @Test
    void tokenExpiresAfter24Hours() {

        String token = jwtService.generateToken(
                createDeveloper());

        Jwt jwt = jwtDecoder.decode(token);

        long seconds = Duration.between(
                jwt.getIssuedAt(),
                jwt.getExpiresAt()).getSeconds();

        assertEquals(86400, seconds);

        assertEquals(
                86400,
                jwtService.getExpirationSeconds());
    }

    @Test
    void tokenSignedWithDifferentKeyIsRejected() {

        String token = jwtService.generateToken(
                createDeveloper());

        byte[] otherKeyBytes = new byte[32];
        Arrays.fill(otherKeyBytes, (byte) 0x31);

        SecretKey otherKey = new SecretKeySpec(
                otherKeyBytes,
                "HmacSHA256");

        JwtDecoder otherDecoder = jwtConfig.jwtDecoder(otherKey);

        assertThrows(
                JwtException.class,
                () -> otherDecoder.decode(token));
    }

    @Test
    void expiredTokenIsRejected() {

        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(JwtConfig.ISSUER)
                .subject("1")
                .issuedAt(
                        now.minus(Duration.ofHours(2)))
                .expiresAt(
                        now.minus(Duration.ofHours(1)))
                .build();

        String expiredToken = jwtEncoder.encode(
                JwtEncoderParameters.from(claims)).getTokenValue();

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(expiredToken));
    }

    @Test
    void unsavedUserCannotReceiveToken() {

        AppUser user = new AppUser();

        user.setEmail("developer@example.com");
        user.setRole(Role.DEVELOPER);

        assertThrows(
                IllegalArgumentException.class,
                () -> jwtService.generateToken(user));
    }
}
