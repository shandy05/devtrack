
package com.devtrack.service;

import com.devtrack.dto.auth.RegisterRequest;
import com.devtrack.dto.auth.RegisterResponse;
import com.devtrack.entity.AppUser;
import com.devtrack.enums.Role;
import com.devtrack.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RegistrationServiceTest {

    private UserRepository userRepository;
    private PasswordEncoder passwordEncoder;
    private RegistrationService registrationService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);

        registrationService = new RegistrationService(
                userRepository,
                passwordEncoder);
    }

    @Test
    void registrationNormalizesEmailAndName() {

        when(passwordEncoder.encode("StrongPassword123!"))
                .thenReturn("encoded-password");

        when(userRepository.save(any(AppUser.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        RegisterResponse response = registrationService.register(
                new RegisterRequest(
                        "  Test Developer  ",
                        "  TEST@EXAMPLE.COM  ",
                        "StrongPassword123!"));

        ArgumentCaptor<AppUser> captor = ArgumentCaptor.forClass(AppUser.class);

        verify(userRepository).save(captor.capture());

        AppUser saved = captor.getValue();

        assertEquals("Test Developer", saved.getFullName());
        assertEquals("test@example.com", saved.getEmail());

        assertEquals("Test Developer", response.fullName());
        assertEquals("test@example.com", response.email());

        verify(userRepository).existsByEmailIgnoreCase(
                "test@example.com");
    }

    @Test
    void registrationHashesPasswordAndAssignsDeveloperRole() {

        when(passwordEncoder.encode("StrongPassword123!"))
                .thenReturn("bcrypt-hash");

        when(userRepository.save(any(AppUser.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        RegisterResponse response = registrationService.register(
                new RegisterRequest(
                        "Test Developer",
                        "developer@example.com",
                        "StrongPassword123!"));

        ArgumentCaptor<AppUser> captor = ArgumentCaptor.forClass(AppUser.class);

        verify(userRepository).save(captor.capture());

        AppUser saved = captor.getValue();

        assertEquals("bcrypt-hash", saved.getPasswordHash());
        assertNotEquals(
                "StrongPassword123!",
                saved.getPasswordHash());

        assertEquals(Role.DEVELOPER, saved.getRole());
        assertTrue(saved.isEnabled());

        assertEquals("DEVELOPER", response.role());

        verify(passwordEncoder).encode(
                "StrongPassword123!");
    }

    @Test
    void duplicateEmailReturns409() {

        when(userRepository.existsByEmailIgnoreCase(
                "developer@example.com")).thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> registrationService.register(
                        new RegisterRequest(
                                "Test Developer",
                                "developer@example.com",
                                "StrongPassword123!")));

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode());

        verify(userRepository, never()).save(
                any(AppUser.class));

        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void passwordOver72Utf8BytesReturns400() {

        // Each character occupies two UTF-8 bytes.
        // 37 characters = 74 bytes.
        String password = "\u00E9".repeat(37);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> registrationService.register(
                        new RegisterRequest(
                                "Test Developer",
                                "developer@example.com",
                                password)));

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode());

        verify(userRepository, never()).save(
                any(AppUser.class));

        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void registrationResponseDoesNotExposePasswordHash() {

        when(passwordEncoder.encode("StrongPassword123!"))
                .thenReturn("private-bcrypt-hash");

        when(userRepository.save(any(AppUser.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        RegisterResponse response = registrationService.register(
                new RegisterRequest(
                        "Test Developer",
                        "developer@example.com",
                        "StrongPassword123!"));

        String responseText = response.toString();

        assertFalse(
                responseText.contains("StrongPassword123!"));

        assertFalse(
                responseText.contains("private-bcrypt-hash"));

        assertEquals("DEVELOPER", response.role());
    }
}
