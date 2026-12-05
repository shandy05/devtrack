
package com.devtrack.controller;

import com.devtrack.config.SecurityConfig;
import com.devtrack.entity.AppUser;
import com.devtrack.enums.Role;
import com.devtrack.repository.UserRepository;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.util.Optional;

import static org.mockito.Mockito.when;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
@Import(SecurityConfig.class)
class UserControllerSecurityTest {

    // Test-only fixture for ActiveUserJwtFilter.
    @org.springframework.beans.factory.annotation.Autowired
    private com.devtrack.repository.UserRepository
            devtrackMvcActiveUserRepository;

    @org.junit.jupiter.api.BeforeEach
    void devtrackAllowActiveJwtUsersInMvcTests() {

        org.mockito.Mockito.lenient()
                .when(
                    devtrackMvcActiveUserRepository.findById(
                        org.mockito.ArgumentMatchers.anyLong()
                    )
                )
                .thenAnswer(invocation -> {

                    Long userId = invocation.getArgument(
                        0,
                        Long.class
                    );

                    com.devtrack.entity.AppUser user =
                            org.mockito.Mockito.mock(
                                com.devtrack.entity.AppUser.class
                            );

                    org.mockito.Mockito.lenient()
                            .when(user.isEnabled())
                            .thenReturn(true);

                    org.mockito.Mockito.lenient()
                            .when(user.getId())
                            .thenReturn(userId);

                    return java.util.Optional.of(user);
                });
    }


    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private AppUser createUser() {

        AppUser user = new AppUser();

        user.setFullName("Test Developer");
        user.setEmail("developer@example.com");
        user.setRole(Role.DEVELOPER);
        user.setEnabled(true);

        return user;
    }

    @Test
    void requestWithoutJwtReturns401() throws Exception {

        mockMvc.perform(
                get("/api/users/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedUserCanAccessProfile()
            throws Exception {

        AppUser user = createUser();

        when(userRepository.findById(1L))
                .thenReturn(Optional.of(user));

        mockMvc.perform(
                get("/api/users/me")
                        .with(jwt().jwt(
                                builder -> builder.subject("1"))))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.fullName")
                                .value("Test Developer"))
                .andExpect(
                        jsonPath("$.email")
                                .value("developer@example.com"))
                .andExpect(
                        jsonPath("$.role")
                                .value("DEVELOPER"));
    }

    @Test
    void disabledUserReturns401() throws Exception {

        AppUser user = createUser();
        user.setEnabled(false);

        when(userRepository.findById(1L))
                .thenReturn(Optional.of(user));

        mockMvc.perform(
                get("/api/users/me")
                        .with(jwt().jwt(
                                builder -> builder.subject("1"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidBearerTokenReturns401()
            throws Exception {

        when(jwtDecoder.decode("invalid-token"))
                .thenThrow(
                        new BadJwtException("Invalid JWT"));

        mockMvc.perform(
                get("/api/users/me")
                        .header(
                                "Authorization",
                                "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unapprovedEndpointReturns403()
            throws Exception {

        // This endpoint is not permitted by SecurityConfig.
        // The denyAll() rule must block authenticated users.

        mockMvc.perform(
                get("/api/internal/restricted")
                        .with(jwt().jwt(
                                builder -> builder.subject("1"))))
                .andExpect(status().isForbidden());
    }
}
