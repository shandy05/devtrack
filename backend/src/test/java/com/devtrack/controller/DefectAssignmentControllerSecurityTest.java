
package com.devtrack.controller;


import com.devtrack.repository.UserRepository;
import com.devtrack.config.SecurityConfig;

import com.devtrack.dto.defect.AssignDefectRequest;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DefectController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = UserRepository.class)
class DefectAssignmentControllerSecurityTest {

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
    private static final Long DEFECT_ID = 1L;
    private static final Long ACTOR_ID = 10L;
    private static final Long DEVELOPER_ID = 20L;

    private static final String ENDPOINT = "/api/projects/1/defects/1/assignee";

    private static final String VALID_JSON = """
            {
              "assigneeId": 20,
              "expectedVersion": 0
            }
            """;

    // ==========================================
    // TEST HELPERS
    // ==========================================

    private MockHttpServletRequestBuilder putAs(
            String jwtSubject,
            String json) {

        return put(ENDPOINT)
                .with(
                        jwt().jwt(
                                builder -> builder.subject(jwtSubject)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
    }

    private DefectResponse successfulResponse() {

        OffsetDateTime now = OffsetDateTime.parse(
                "2026-12-02T07:19:19Z");

        return new DefectResponse(
                DEFECT_ID,
                PROJECT_ID,
                "DVT",

                "Login button does not respond",
                "Login form cannot be submitted",

                null,
                null,
                null,
                "macOS Safari",

                DefectStatus.ASSIGNED,
                DefectPriority.HIGH,
                DefectSeverity.MAJOR,

                30L,
                "Test Reporter",

                DEVELOPER_ID,
                "Test Developer",

                null,

                now,
                now,
                null,
                null,

                1L);
    }

    private void mockAssignmentError(
            HttpStatus httpStatus,
            String message) {

        when(
                defectService.assignDefect(
                        eq(PROJECT_ID),
                        eq(DEFECT_ID),
                        any(AssignDefectRequest.class),
                        eq(ACTOR_ID)))
                .thenThrow(
                        new ResponseStatusException(
                                httpStatus,
                                message));
    }

    // ==========================================
    // 1. SUCCESSFUL DEFECT ASSIGNMENT
    // ==========================================

    @Test
    void authenticatedManagerCanAssignDefect()
            throws Exception {

        when(
                defectService.assignDefect(
                        eq(PROJECT_ID),
                        eq(DEFECT_ID),
                        any(AssignDefectRequest.class),
                        eq(ACTOR_ID)))
                .thenReturn(successfulResponse());

        mockMvc.perform(
                putAs("10", VALID_JSON))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.id").value(1))
                .andExpect(
                        jsonPath("$.projectId").value(1))
                .andExpect(
                        jsonPath("$.projectKey").value("DVT"))
                .andExpect(
                        jsonPath("$.status").value("ASSIGNED"))
                .andExpect(
                        jsonPath("$.assignedToId").value(20))
                .andExpect(
                        jsonPath("$.assignedToName")
                                .value("Test Developer"))
                .andExpect(
                        jsonPath("$.version").value(1));

        verify(defectService, times(1))
                .assignDefect(
                        eq(PROJECT_ID),
                        eq(DEFECT_ID),
                        argThat(request -> request.assigneeId()
                                .equals(DEVELOPER_ID)
                                &&
                                request.expectedVersion()
                                        .equals(0L)),
                        eq(ACTOR_ID));
    }

    // ==========================================
    // 2. MISSING JWT
    // ==========================================

    @Test
    void missingJwtReturns401()
            throws Exception {

        mockMvc.perform(
                put(ENDPOINT)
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
                putAs(
                        "invalid-user-id",
                        VALID_JSON))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 4. MISSING ASSIGNEE
    // ==========================================

    @Test
    void missingAssigneeReturns400()
            throws Exception {

        String json = """
                {
                  "expectedVersion": 0
                }
                """;

        mockMvc.perform(
                putAs("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 5. INVALID ASSIGNEE ID
    // ==========================================

    @Test
    void zeroAssigneeIdReturns400()
            throws Exception {

        String json = """
                {
                  "assigneeId": 0,
                  "expectedVersion": 0
                }
                """;

        mockMvc.perform(
                putAs("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 6. MISSING EXPECTED VERSION
    // ==========================================

    @Test
    void missingExpectedVersionReturns400()
            throws Exception {

        String json = """
                {
                  "assigneeId": 20
                }
                """;

        mockMvc.perform(
                putAs("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 7. NEGATIVE EXPECTED VERSION
    // ==========================================

    @Test
    void negativeExpectedVersionReturns400()
            throws Exception {

        String json = """
                {
                  "assigneeId": 20,
                  "expectedVersion": -1
                }
                """;

        mockMvc.perform(
                putAs("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 8. MALFORMED JSON
    // ==========================================

    @Test
    void malformedJsonReturns400()
            throws Exception {

        mockMvc.perform(
                putAs(
                        "10",
                        "{\"assigneeId\":20,"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 9. INVALID PROJECT ID
    // ==========================================

    @Test
    void invalidProjectIdReturns400()
            throws Exception {

        mockMvc.perform(
                put("/api/projects/invalid/defects/1/assignee")
                        .with(
                                jwt().jwt(
                                        builder -> builder.subject("10")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 10. INVALID DEFECT ID
    // ==========================================

    @Test
    void invalidDefectIdReturns400()
            throws Exception {

        mockMvc.perform(
                put("/api/projects/1/defects/invalid/assignee")
                        .with(
                                jwt().jwt(
                                        builder -> builder.subject("10")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 11. DEVELOPER CANNOT ASSIGN
    // ==========================================

    @Test
    void developerAssignmentReturns403()
            throws Exception {

        mockAssignmentError(
                HttpStatus.FORBIDDEN,
                "Only project managers can assign defects");

        mockMvc.perform(
                putAs("10", VALID_JSON))
                .andExpect(status().isForbidden());

        verify(defectService)
                .assignDefect(
                        eq(PROJECT_ID),
                        eq(DEFECT_ID),
                        any(AssignDefectRequest.class),
                        eq(ACTOR_ID));
    }

    // ==========================================
    // 12. MANAGER WITHOUT PROJECT PERMISSION
    // ==========================================

    @Test
    void unauthorizedManagerReturns403()
            throws Exception {

        mockAssignmentError(
                HttpStatus.FORBIDDEN,
                "You cannot assign defects in this project");

        mockMvc.perform(
                putAs("10", VALID_JSON))
                .andExpect(status().isForbidden());
    }

    // ==========================================
    // 13. INELIGIBLE ASSIGNEE
    // ==========================================

    @Test
    void ineligibleAssigneeReturns400()
            throws Exception {

        mockAssignmentError(
                HttpStatus.BAD_REQUEST,
                "Assignee must be an active project developer");

        mockMvc.perform(
                putAs("10", VALID_JSON))
                .andExpect(status().isBadRequest());
    }

    // ==========================================
    // 14. MISSING DEFECT
    // ==========================================

    @Test
    void missingDefectReturns404()
            throws Exception {

        mockAssignmentError(
                HttpStatus.NOT_FOUND,
                "Defect not found");

        mockMvc.perform(
                putAs("10", VALID_JSON))
                .andExpect(status().isNotFound());
    }

    // ==========================================
    // 15. DEFECT BELONGS TO ANOTHER PROJECT
    // ==========================================

    @Test
    void wrongProjectDefectReturns404()
            throws Exception {

        mockAssignmentError(
                HttpStatus.NOT_FOUND,
                "Defect does not belong to this project");

        mockMvc.perform(
                putAs("10", VALID_JSON))
                .andExpect(status().isNotFound());
    }

    // ==========================================
    // 16. ARCHIVED PROJECT
    // ==========================================

    @Test
    void archivedProjectReturns409()
            throws Exception {

        mockAssignmentError(
                HttpStatus.CONFLICT,
                "Cannot assign defects in an archived project");

        mockMvc.perform(
                putAs("10", VALID_JSON))
                .andExpect(status().isConflict());
    }

    // ==========================================
    // 17. STALE DEFECT VERSION
    // ==========================================

    @Test
    void staleVersionReturns409()
            throws Exception {

        mockAssignmentError(
                HttpStatus.CONFLICT,
                "Defect has been modified");

        mockMvc.perform(
                putAs("10", VALID_JSON))
                .andExpect(status().isConflict());

        verify(defectService)
                .assignDefect(
                        eq(PROJECT_ID),
                        eq(DEFECT_ID),
                        any(AssignDefectRequest.class),
                        eq(ACTOR_ID));
    }

    // ==========================================
    // 18. DUPLICATE ASSIGNMENT
    // ==========================================

    @Test
    void duplicateAssignmentReturns409()
            throws Exception {

        mockAssignmentError(
                HttpStatus.CONFLICT,
                "Defect already assigned to this developer");

        mockMvc.perform(
                putAs("10", VALID_JSON))
                .andExpect(status().isConflict());
    }
}
