
package com.devtrack.controller;


import com.devtrack.repository.UserRepository;
import com.devtrack.config.SecurityConfig;
import com.devtrack.dto.defect.DefectResponse;
import com.devtrack.dto.defect.UpdateDefectStatusRequest;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DefectController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = UserRepository.class)
class DefectStatusControllerSecurityTest {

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

    private static final String ENDPOINT = "/api/projects/1/defects/1/status";

    private static final String VALID_JSON = """
            {
              "status": "IN_PROGRESS",
              "expectedVersion": 1
            }
            """;

    // ==========================================
    // TEST HELPERS
    // ==========================================

    private MockHttpServletRequestBuilder patchAs(
            String jwtSubject,
            String json) {

        return patch(ENDPOINT)
                .with(
                        jwt().jwt(builder -> builder.subject(jwtSubject)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
    }

    private DefectResponse sampleResponse(
            DefectStatus defectStatus,
            long version) {

        OffsetDateTime now = OffsetDateTime.parse(
                "2026-12-02T07:31:29Z");

        OffsetDateTime resolvedAt = null;
        OffsetDateTime closedAt = null;

        if (defectStatus == DefectStatus.RESOLVED ||
                defectStatus == DefectStatus.VERIFIED ||
                defectStatus == DefectStatus.CLOSED) {
            resolvedAt = now;
        }

        if (defectStatus == DefectStatus.CLOSED) {
            closedAt = now.plusMinutes(5);
        }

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

                defectStatus,
                DefectPriority.HIGH,
                DefectSeverity.MAJOR,

                30L,
                "Test Reporter",

                1L,
                "Test Developer",

                null,

                now,
                now,
                resolvedAt,
                closedAt,

                version);
    }

    private ResultActions assertSuccessfulUpdate(
            DefectStatus requestedStatus,
            long expectedVersion,
            long returnedVersion) throws Exception {

        when(
                defectService.updateDefectStatus(
                        eq(PROJECT_ID),
                        eq(DEFECT_ID),
                        any(UpdateDefectStatusRequest.class),
                        eq(ACTOR_ID)))
                .thenReturn(
                        sampleResponse(
                                requestedStatus,
                                returnedVersion));

        String json = String.format(
                """
                        {
                          "status": "%s",
                          "expectedVersion": %d
                        }
                        """,
                requestedStatus.name(),
                expectedVersion);

        ResultActions result = mockMvc.perform(
                patchAs("10", json))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.id").value(1))
                .andExpect(
                        jsonPath("$.projectId").value(1))
                .andExpect(
                        jsonPath("$.projectKey").value("DVT"))
                .andExpect(
                        jsonPath("$.status")
                                .value(requestedStatus.name()))
                .andExpect(
                        jsonPath("$.assignedToId").value(1))
                .andExpect(
                        jsonPath("$.version")
                                .value(returnedVersion));

        verify(defectService, times(1))
                .updateDefectStatus(
                        eq(PROJECT_ID),
                        eq(DEFECT_ID),
                        argThat(request -> request != null
                                && request.status() == requestedStatus
                                && Long.valueOf(expectedVersion)
                                        .equals(
                                                request.expectedVersion())),
                        eq(ACTOR_ID));

        return result;
    }

    private void assertServiceError(
            HttpStatus errorStatus,
            String message) throws Exception {

        when(
                defectService.updateDefectStatus(
                        eq(PROJECT_ID),
                        eq(DEFECT_ID),
                        any(UpdateDefectStatusRequest.class),
                        eq(ACTOR_ID)))
                .thenThrow(
                        new ResponseStatusException(
                                errorStatus,
                                message));

        mockMvc.perform(
                patchAs("10", VALID_JSON))
                .andExpect(
                        status().is(errorStatus.value()));

        verify(defectService, times(1))
                .updateDefectStatus(
                        eq(PROJECT_ID),
                        eq(DEFECT_ID),
                        any(UpdateDefectStatusRequest.class),
                        eq(ACTOR_ID));
    }

    // ==========================================
    // 1. IN_PROGRESS SUCCESS
    // ==========================================

    @Test
    void validInProgressUpdateReturns200()
            throws Exception {

        assertSuccessfulUpdate(
                DefectStatus.IN_PROGRESS,
                1L,
                2L);
    }

    // ==========================================
    // 2. RESOLVED RESPONSE
    // ==========================================

    @Test
    void resolvedResponseIncludesTimestamp()
            throws Exception {

        assertSuccessfulUpdate(
                DefectStatus.RESOLVED,
                2L,
                3L)
                .andExpect(
                        jsonPath("$.resolvedAt").isNotEmpty())
                .andExpect(
                        jsonPath("$.closedAt").value(nullValue()));
    }

    // ==========================================
    // 3. VERIFIED RESPONSE
    // ==========================================

    @Test
    void verifiedResponseReturns200()
            throws Exception {

        assertSuccessfulUpdate(
                DefectStatus.VERIFIED,
                3L,
                4L)
                .andExpect(
                        jsonPath("$.resolvedAt").isNotEmpty());
    }

    // ==========================================
    // 4. CLOSED RESPONSE
    // ==========================================

    @Test
    void closedResponseIncludesTimestamp()
            throws Exception {

        assertSuccessfulUpdate(
                DefectStatus.CLOSED,
                4L,
                5L)
                .andExpect(
                        jsonPath("$.resolvedAt").isNotEmpty())
                .andExpect(
                        jsonPath("$.closedAt").isNotEmpty());
    }

    // ==========================================
    // 5. REOPENED RESPONSE
    // ==========================================

    @Test
    void reopenedResponseHasClearedTimestamps()
            throws Exception {

        assertSuccessfulUpdate(
                DefectStatus.REOPENED,
                5L,
                6L)
                .andExpect(
                        jsonPath("$.resolvedAt").value(nullValue()))
                .andExpect(
                        jsonPath("$.closedAt").value(nullValue()));
    }

    // ==========================================
    // 6. MISSING JWT
    // ==========================================

    @Test
    void missingJwtReturns401()
            throws Exception {

        mockMvc.perform(
                patch(ENDPOINT)
                        .contentType(
                                MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 7. INVALID JWT SUBJECT
    // ==========================================

    @Test
    void invalidJwtSubjectReturns401()
            throws Exception {

        mockMvc.perform(
                patchAs(
                        "invalid-user-id",
                        VALID_JSON))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 8. MISSING REQUEST BODY
    // ==========================================

    @Test
    void missingRequestBodyReturns400()
            throws Exception {

        mockMvc.perform(
                patchAs("10", ""))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 9. MISSING STATUS
    // ==========================================

    @Test
    void missingStatusReturns400()
            throws Exception {

        String json = """
                {
                  "expectedVersion": 1
                }
                """;

        mockMvc.perform(
                patchAs("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 10. NULL STATUS
    // ==========================================

    @Test
    void nullStatusReturns400()
            throws Exception {

        String json = """
                {
                  "status": null,
                  "expectedVersion": 1
                }
                """;

        mockMvc.perform(
                patchAs("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 11. UNKNOWN STATUS
    // ==========================================

    @Test
    void unknownStatusReturns400()
            throws Exception {

        String json = """
                {
                  "status": "UNKNOWN",
                  "expectedVersion": 1
                }
                """;

        mockMvc.perform(
                patchAs("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 12. MISSING EXPECTED VERSION
    // ==========================================

    @Test
    void missingExpectedVersionReturns400()
            throws Exception {

        String json = """
                {
                  "status": "IN_PROGRESS"
                }
                """;

        mockMvc.perform(
                patchAs("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 13. NEGATIVE EXPECTED VERSION
    // ==========================================

    @Test
    void negativeExpectedVersionReturns400()
            throws Exception {

        String json = """
                {
                  "status": "IN_PROGRESS",
                  "expectedVersion": -1
                }
                """;

        mockMvc.perform(
                patchAs("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 14. MALFORMED JSON
    // ==========================================

    @Test
    void malformedJsonReturns400()
            throws Exception {

        mockMvc.perform(
                patchAs(
                        "10",
                        "{\"status\":\"IN_PROGRESS\","))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 15. NON-NUMERIC VERSION
    // ==========================================

    @Test
    void nonNumericVersionReturns400()
            throws Exception {

        String json = """
                {
                  "status": "IN_PROGRESS",
                  "expectedVersion": "invalid"
                }
                """;

        mockMvc.perform(
                patchAs("10", json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 16. INVALID PROJECT ID
    // ==========================================

    @Test
    void invalidProjectIdReturns400()
            throws Exception {

        mockMvc.perform(
                patch(
                        "/api/projects/invalid/defects/1/status")
                        .with(
                                jwt().jwt(builder -> builder.subject("10")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 17. INVALID DEFECT ID
    // ==========================================

    @Test
    void invalidDefectIdReturns400()
            throws Exception {

        mockMvc.perform(
                patch(
                        "/api/projects/1/defects/invalid/status")
                        .with(
                                jwt().jwt(builder -> builder.subject("10")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 18. ROLE PERMISSION FAILURE
    // ==========================================

    @Test
    void unauthorizedRoleReturns403()
            throws Exception {

        assertServiceError(
                HttpStatus.FORBIDDEN,
                "Only the assigned developer can perform this transition");
    }

    // ==========================================
    // 19. PROJECT ROLE PERMISSION FAILURE
    // ==========================================

    @Test
    void inactiveRoleMembershipReturns403()
            throws Exception {

        assertServiceError(
                HttpStatus.FORBIDDEN,
                "Active project membership is required");
    }

    // ==========================================
    // 20. DEFECT NOT FOUND
    // ==========================================

    @Test
    void missingDefectReturns404()
            throws Exception {

        assertServiceError(
                HttpStatus.NOT_FOUND,
                "Defect not found");
    }

    // ==========================================
    // 21. DEFECT IN ANOTHER PROJECT
    // ==========================================

    @Test
    void wrongProjectDefectReturns404()
            throws Exception {

        assertServiceError(
                HttpStatus.NOT_FOUND,
                "Defect does not belong to this project");
    }

    // ==========================================
    // 22. INVALID STATUS TRANSITION
    // ==========================================

    @Test
    void invalidTransitionReturns409()
            throws Exception {

        assertServiceError(
                HttpStatus.CONFLICT,
                "Invalid defect status transition");
    }

    // ==========================================
    // 23. STALE VERSION
    // ==========================================

    @Test
    void staleVersionReturns409()
            throws Exception {

        assertServiceError(
                HttpStatus.CONFLICT,
                "Defect has been modified. Refresh and retry.");
    }

    // ==========================================
    // 24. ARCHIVED PROJECT
    // ==========================================

    @Test
    void archivedProjectReturns409()
            throws Exception {

        assertServiceError(
                HttpStatus.CONFLICT,
                "Cannot change defects in an archived project");
    }

    // ==========================================
    // 25. DISABLED ACCOUNT
    // ==========================================

    @Test
    void disabledUserReturns401()
            throws Exception {

        assertServiceError(
                HttpStatus.UNAUTHORIZED,
                "User account is disabled");
    }

    // ==========================================
    // 26. CONCURRENT UPDATE
    // ==========================================

    @Test
    void concurrentModificationReturns409()
            throws Exception {

        assertServiceError(
                HttpStatus.CONFLICT,
                "Defect was modified concurrently");
    }
}
