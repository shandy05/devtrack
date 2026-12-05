
package com.devtrack.controller;


import com.devtrack.repository.UserRepository;
import com.devtrack.config.SecurityConfig;
import com.devtrack.dto.defect.DefectCreateRequest;
import com.devtrack.dto.defect.DefectResponse;
import com.devtrack.enums.DefectPriority;
import com.devtrack.enums.DefectSeverity;
import com.devtrack.enums.DefectStatus;
import com.devtrack.service.DefectService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DefectController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = UserRepository.class)
class DefectControllerSecurityTest {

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
    private DefectService defectService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static final Long PROJECT_ID = 1L;
    private static final Long USER_ID = 10L;

    private static final String ENDPOINT = "/api/projects/1/defects";

    private static final String VALID_JSON = """
            {
              "title": "Login button not responding",
              "description": "Login form cannot be submitted",
              "priority": "HIGH",
              "severity": "MAJOR"
            }
            """;

    // ==========================================
    // TEST HELPERS
    // ==========================================

    private MockHttpServletRequestBuilder authenticatedPost(
            String jwtSubject,
            String json) {

        return post(ENDPOINT)
                .with(
                        jwt().jwt(builder -> builder.subject(jwtSubject)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
    }

    private DefectResponse successfulResponse() {

        OffsetDateTime now = OffsetDateTime.parse(
                "2026-12-01T16:47:45Z");

        return new DefectResponse(
                100L,
                PROJECT_ID,
                "DVT",

                "Login button not responding",
                "Login form cannot be submitted",

                null,
                null,
                null,
                null,

                DefectStatus.NEW,
                DefectPriority.HIGH,
                DefectSeverity.MAJOR,

                USER_ID,
                "Test Developer",

                null,
                null,

                null,

                now,
                now,
                null,
                null,

                0L);
    }

    private void mockServiceError(
            HttpStatus httpStatus,
            String message) {

        when(
                defectService.createDefect(
                        eq(PROJECT_ID),
                        any(DefectCreateRequest.class),
                        eq(USER_ID)))
                .thenThrow(
                        new ResponseStatusException(
                                httpStatus,
                                message));
    }

    // ==========================================
    // 1. SUCCESSFUL CREATION
    // ==========================================

    @Test
    void authenticatedDeveloperCanCreateDefect()
            throws Exception {

        when(
                defectService.createDefect(
                        eq(PROJECT_ID),
                        any(DefectCreateRequest.class),
                        eq(USER_ID)))
                .thenReturn(successfulResponse());

        mockMvc.perform(
                authenticatedPost("10", VALID_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.projectId").value(1))
                .andExpect(jsonPath("$.projectKey").value("DVT"))
                .andExpect(
                        jsonPath("$.status").value("NEW"))
                .andExpect(
                        jsonPath("$.priority").value("HIGH"))
                .andExpect(
                        jsonPath("$.severity").value("MAJOR"))
                .andExpect(
                        jsonPath("$.reportedById").value(10))
                .andExpect(
                        jsonPath("$.assignedToId").isEmpty())
                .andExpect(
                        jsonPath("$.version").value(0));

        verify(defectService, times(1))
                .createDefect(
                        eq(PROJECT_ID),
                        any(DefectCreateRequest.class),
                        eq(USER_ID));
    }

    // ==========================================
    // 2. UNAUTHENTICATED REQUEST
    // ==========================================

    @Test
    void missingJwtReturns401()
            throws Exception {

        mockMvc.perform(
                post(ENDPOINT)
                        .contentType(
                                MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 3. INVALID JWT SUBJECT
    // ==========================================

    @Test
    void invalidJwtSubjectReturns401()
            throws Exception {

        mockMvc.perform(
                authenticatedPost(
                        "not-a-valid-user-id",
                        VALID_JSON))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 4. BLANK TITLE
    // ==========================================

    @Test
    void blankTitleReturns400()
            throws Exception {

        String json = """
                {
                  "title": "   ",
                  "description": "Valid description"
                }
                """;

        mockMvc.perform(
                authenticatedPost("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 5. MISSING DESCRIPTION
    // ==========================================

    @Test
    void missingDescriptionReturns400()
            throws Exception {

        String json = """
                {
                  "title": "Valid title"
                }
                """;

        mockMvc.perform(
                authenticatedPost("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 6. TITLE EXCEEDS MAXIMUM LENGTH
    // ==========================================

    @Test
    void oversizedTitleReturns400()
            throws Exception {

        String json = """
                {
                  "title": "%s",
                  "description": "Valid description"
                }
                """.formatted("A".repeat(201));

        mockMvc.perform(
                authenticatedPost("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 7. DESCRIPTION EXCEEDS MAXIMUM LENGTH
    // ==========================================

    @Test
    void oversizedDescriptionReturns400()
            throws Exception {

        String json = """
                {
                  "title": "Valid title",
                  "description": "%s"
                }
                """.formatted("A".repeat(5001));

        mockMvc.perform(
                authenticatedPost("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 8. INVALID PRIORITY ENUM
    // ==========================================

    @Test
    void invalidPriorityReturns400()
            throws Exception {

        String json = """
                {
                  "title": "Login issue",
                  "description": "Login fails",
                  "priority": "IMMEDIATE"
                }
                """;

        mockMvc.perform(
                authenticatedPost("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 9. INVALID SEVERITY ENUM
    // ==========================================

    @Test
    void invalidSeverityReturns400()
            throws Exception {

        String json = """
                {
                  "title": "Login issue",
                  "description": "Login fails",
                  "severity": "EXTREME"
                }
                """;

        mockMvc.perform(
                authenticatedPost("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 10. PAST DUE DATE
    // ==========================================

    @Test
    void pastDueDateReturns400()
            throws Exception {

        String json = """
                {
                  "title": "Login issue",
                  "description": "Login fails",
                  "dueDate": "2000-01-01"
                }
                """;

        mockMvc.perform(
                authenticatedPost("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 11. MALFORMED JSON
    // ==========================================

    @Test
    void malformedJsonReturns400()
            throws Exception {

        mockMvc.perform(
                authenticatedPost(
                        "10",
                        "{\"title\":"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 12. PROJECT DOES NOT EXIST
    // ==========================================

    @Test
    void missingProjectReturns404()
            throws Exception {

        mockServiceError(
                HttpStatus.NOT_FOUND,
                "Project not found");

        mockMvc.perform(
                authenticatedPost("10", VALID_JSON))
                .andExpect(status().isNotFound());

        verify(defectService)
                .createDefect(
                        eq(PROJECT_ID),
                        any(DefectCreateRequest.class),
                        eq(USER_ID));
    }

    // ==========================================
    // 13. USER HAS NO PROJECT ACCESS
    // ==========================================

    @Test
    void nonMemberReturns404()
            throws Exception {

        mockServiceError(
                HttpStatus.NOT_FOUND,
                "Project not found");

        mockMvc.perform(
                authenticatedPost("10", VALID_JSON))
                .andExpect(status().isNotFound());

        verify(defectService)
                .createDefect(
                        eq(PROJECT_ID),
                        any(DefectCreateRequest.class),
                        eq(USER_ID));
    }

    // ==========================================
    // 14. ARCHIVED PROJECT
    // ==========================================

    @Test
    void archivedProjectReturns409()
            throws Exception {

        mockServiceError(
                HttpStatus.CONFLICT,
                "Cannot create defects in an archived project");

        mockMvc.perform(
                authenticatedPost("10", VALID_JSON))
                .andExpect(status().isConflict());

        verify(defectService)
                .createDefect(
                        eq(PROJECT_ID),
                        any(DefectCreateRequest.class),
                        eq(USER_ID));
    }

    // ==========================================
    // 15. DISABLED USER
    // ==========================================

    @Test
    void disabledUserReturns401()
            throws Exception {

        mockServiceError(
                HttpStatus.UNAUTHORIZED,
                "User account is disabled");

        mockMvc.perform(
                authenticatedPost("10", VALID_JSON))
                .andExpect(status().isUnauthorized());

        verify(defectService)
                .createDefect(
                        eq(PROJECT_ID),
                        any(DefectCreateRequest.class),
                        eq(USER_ID));
    }
}
