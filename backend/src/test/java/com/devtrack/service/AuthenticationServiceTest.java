
package com.devtrack.service;

import com.devtrack.dto.auth.LoginRequest;
import com.devtrack.entity.AppUser;
import com.devtrack.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthenticationServiceTest {

    private UserRepository userRepository;
    private PasswordEncoder passwordEncoder;
    private AuthenticationService authenticationService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);

        authenticationService = new AuthenticationService(
                userRepository,
                passwordEncoder);
    }

    private AppUser createUser() {
        AppUser user = new AppUser();
        user.setEmail("developer@example.com");
        user.setFullName("Test Developer");
        user.setPasswordHash("stored-bcrypt-hash");
        user.setEnabled(true);
        return user;
    }

    @Test
    void loginWithCorrectPasswordSucceeds() {
        AppUser user = createUser();

        when(userRepository.findByEmailIgnoreCase(
                "developer@example.com")).thenReturn(Optional.of(user));

        when(passwordEncoder.matches(
                "CorrectPassword123!",
                "stored-bcrypt-hash")).thenReturn(true);

        AppUser result = authenticationService.authenticate(
                new LoginRequest(
                        "developer@example.com",
                        "CorrectPassword123!"));

        assertSame(user, result);
    }

    @Test
    void loginWithWrongPasswordReturns401() {
        AppUser user = createUser();

        when(userRepository.findByEmailIgnoreCase(
                "developer@example.com")).thenReturn(Optional.of(user));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> authenticationService.authenticate(
                        new LoginRequest(
                                "developer@example.com",
                                "WrongPassword123!")));

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode());
    }

    @Test
    void loginWithUnknownEmailReturns401() {
        when(userRepository.findByEmailIgnoreCase(
                "unknown@example.com")).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> authenticationService.authenticate(
                        new LoginRequest(
                                "unknown@example.com",
                                "SomePassword123!")));

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode());
    }

    @Test
    void disabledUserCannotLogin() {
        AppUser user = createUser();
        user.setEnabled(false);

        when(userRepository.findByEmailIgnoreCase(
                "developer@example.com")).thenReturn(Optional.of(user));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> authenticationService.authenticate(
                        new LoginRequest(
                                "developer@example.com",
                                "CorrectPassword123!")));

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode());

        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void loginEmailIsTrimmedAndNormalized() {
        AppUser user = createUser();

        when(userRepository.findByEmailIgnoreCase(
                "developer@example.com")).thenReturn(Optional.of(user));

        when(passwordEncoder.matches(
                "CorrectPassword123!",
                "stored-bcrypt-hash")).thenReturn(true);

        AppUser result = authenticationService.authenticate(
                new LoginRequest(
                        "  DEVELOPER@EXAMPLE.COM  ",
                        "CorrectPassword123!"));

        assertSame(user, result);

        verify(userRepository).findByEmailIgnoreCase(
                "developer@example.com");
    }
}
