
package com.devtrack.controller;


import com.devtrack.repository.UserRepository;
import com.devtrack.config.SecurityConfig;
import com.devtrack.dto.defect.DefectResponse;
import com.devtrack.enums.DefectPriority;
import com.devtrack.enums.DefectSeverity;
import com.devtrack.enums.DefectStatus;
import com.devtrack.service.DefectService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DefectController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = UserRepository.class)
class DefectListingControllerSecurityTest {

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

    // ==========================================
    // TEST HELPERS
    // ==========================================

    private MockHttpServletRequestBuilder getAs(
            String jwtSubject) {

        return get(ENDPOINT)
                .with(
                        jwt().jwt(builder -> builder.subject(jwtSubject)));
    }

    private DefectResponse sampleDefect() {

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
                "macOS Safari",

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

    private Page<DefectResponse> samplePage() {

        return new PageImpl<>(
                List.of(sampleDefect()),
                PageRequest.of(0, 10),
                1);
    }

    private Page<DefectResponse> emptyPage(
            int page,
            int size) {

        return Page.empty(
                PageRequest.of(page, size));
    }

    private void mockListing(
            DefectStatus defectStatus,
            DefectPriority priority,
            DefectSeverity severity,
            int page,
            int size,
            Page<DefectResponse> result) {

        when(
                defectService.getProjectDefects(
                        eq(PROJECT_ID),
                        eq(defectStatus),
                        eq(priority),
                        eq(severity),
                        eq(page),
                        eq(size),
                        eq(USER_ID)))
                .thenReturn(result);
    }

    private void mockListingError(
            HttpStatus httpStatus,
            int page,
            int size) {

        when(
                defectService.getProjectDefects(
                        eq(PROJECT_ID),
                        isNull(),
                        isNull(),
                        isNull(),
                        eq(page),
                        eq(size),
                        eq(USER_ID)))
                .thenThrow(
                        new ResponseStatusException(
                                httpStatus,
                                "Defect listing rejected"));
    }

    // ==========================================
    // 1. DEFAULT LISTING
    // ==========================================

    @Test
    void authenticatedUserCanListDefects()
            throws Exception {

        mockListing(
                null,
                null,
                null,
                0,
                10,
                samplePage());

        mockMvc.perform(
                getAs("10"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.content[0].id").value(100))
                .andExpect(
                        jsonPath("$.content[0].projectKey")
                                .value("DVT"))
                .andExpect(
                        jsonPath("$.content[0].status")
                                .value("NEW"))
                .andExpect(
                        jsonPath("$.content[0].priority")
                                .value("HIGH"))
                .andExpect(
                        jsonPath("$.totalElements").value(1))
                .andExpect(
                        jsonPath("$.totalPages").value(1))
                .andExpect(
                        jsonPath("$.number").value(0))
                .andExpect(
                        jsonPath("$.size").value(10));

        verify(defectService)
                .getProjectDefects(
                        PROJECT_ID,
                        null,
                        null,
                        null,
                        0,
                        10,
                        USER_ID);
    }

    // ==========================================
    // 2. COMBINED FILTERS
    // ==========================================

    @Test
    void combinedFiltersArePassedToService()
            throws Exception {

        mockListing(
                DefectStatus.NEW,
                DefectPriority.HIGH,
                DefectSeverity.MAJOR,
                0,
                10,
                samplePage());

        mockMvc.perform(
                getAs("10")
                        .param("status", "NEW")
                        .param("priority", "HIGH")
                        .param("severity", "MAJOR"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.totalElements").value(1));

        verify(defectService)
                .getProjectDefects(
                        PROJECT_ID,
                        DefectStatus.NEW,
                        DefectPriority.HIGH,
                        DefectSeverity.MAJOR,
                        0,
                        10,
                        USER_ID);
    }

    // ==========================================
    // 3. STATUS FILTER
    // ==========================================

    @Test
    void statusFilterIsPassedToService()
            throws Exception {

        mockListing(
                DefectStatus.IN_PROGRESS,
                null,
                null,
                0,
                10,
                emptyPage(0, 10));

        mockMvc.perform(
                getAs("10")
                        .param("status", "IN_PROGRESS"))
                .andExpect(status().isOk());

        verify(defectService)
                .getProjectDefects(
                        PROJECT_ID,
                        DefectStatus.IN_PROGRESS,
                        null,
                        null,
                        0,
                        10,
                        USER_ID);
    }

    // ==========================================
    // 4. PRIORITY FILTER
    // ==========================================

    @Test
    void priorityFilterIsPassedToService()
            throws Exception {

        mockListing(
                null,
                DefectPriority.URGENT,
                null,
                0,
                10,
                emptyPage(0, 10));

        mockMvc.perform(
                getAs("10")
                        .param("priority", "URGENT"))
                .andExpect(status().isOk());

        verify(defectService)
                .getProjectDefects(
                        PROJECT_ID,
                        null,
                        DefectPriority.URGENT,
                        null,
                        0,
                        10,
                        USER_ID);
    }

    // ==========================================
    // 5. SEVERITY FILTER
    // ==========================================

    @Test
    void severityFilterIsPassedToService()
            throws Exception {

        mockListing(
                null,
                null,
                DefectSeverity.CRITICAL,
                0,
                10,
                emptyPage(0, 10));

        mockMvc.perform(
                getAs("10")
                        .param("severity", "CRITICAL"))
                .andExpect(status().isOk());

        verify(defectService)
                .getProjectDefects(
                        PROJECT_ID,
                        null,
                        null,
                        DefectSeverity.CRITICAL,
                        0,
                        10,
                        USER_ID);
    }

    // ==========================================
    // 6. EMPTY RESULTS
    // ==========================================

    @Test
    void noMatchingDefectsReturnsEmptyPage()
            throws Exception {

        mockListing(
                null,
                DefectPriority.LOW,
                null,
                0,
                10,
                emptyPage(0, 10));

        mockMvc.perform(
                getAs("10")
                        .param("priority", "LOW"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.content").isEmpty())
                .andExpect(
                        jsonPath("$.totalElements").value(0));
    }

    // ==========================================
    // 7. PAGINATION PARAMETERS
    // ==========================================

    @Test
    void customPaginationIsPassedToService()
            throws Exception {

        mockListing(
                null,
                null,
                null,
                1,
                5,
                emptyPage(1, 5));

        mockMvc.perform(
                getAs("10")
                        .param("page", "1")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.number").value(1))
                .andExpect(
                        jsonPath("$.size").value(5));

        verify(defectService)
                .getProjectDefects(
                        PROJECT_ID,
                        null,
                        null,
                        null,
                        1,
                        5,
                        USER_ID);
    }

    // ==========================================
    // 8. MISSING JWT
    // ==========================================

    @Test
    void missingJwtReturns401()
            throws Exception {

        mockMvc.perform(
                get(ENDPOINT))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 9. INVALID JWT SUBJECT
    // ==========================================

    @Test
    void invalidJwtSubjectReturns401()
            throws Exception {

        mockMvc.perform(
                getAs("invalid-user-id"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 10. INVALID STATUS
    // ==========================================

    @Test
    void invalidStatusReturns400()
            throws Exception {

        mockMvc.perform(
                getAs("10")
                        .param("status", "UNKNOWN"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 11. INVALID PRIORITY
    // ==========================================

    @Test
    void invalidPriorityReturns400()
            throws Exception {

        mockMvc.perform(
                getAs("10")
                        .param("priority", "IMMEDIATE"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 12. INVALID SEVERITY
    // ==========================================

    @Test
    void invalidSeverityReturns400()
            throws Exception {

        mockMvc.perform(
                getAs("10")
                        .param("severity", "EXTREME"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }

    // ==========================================
    // 13. NEGATIVE PAGE
    // ==========================================

    @Test
    void negativePageReturns400()
            throws Exception {

        mockListingError(
                HttpStatus.BAD_REQUEST,
                -1,
                10);

        mockMvc.perform(
                getAs("10")
                        .param("page", "-1"))
                .andExpect(status().isBadRequest());

        verify(defectService)
                .getProjectDefects(
                        PROJECT_ID,
                        null,
                        null,
                        null,
                        -1,
                        10,
                        USER_ID);
    }

    // ==========================================
    // 14. ZERO PAGE SIZE
    // ==========================================

    @Test
    void zeroPageSizeReturns400()
            throws Exception {

        mockListingError(
                HttpStatus.BAD_REQUEST,
                0,
                0);

        mockMvc.perform(
                getAs("10")
                        .param("size", "0"))
                .andExpect(status().isBadRequest());
    }

    // ==========================================
    // 15. PAGE SIZE ABOVE MAXIMUM
    // ==========================================

    @Test
    void excessivePageSizeReturns400()
            throws Exception {

        mockListingError(
                HttpStatus.BAD_REQUEST,
                0,
                101);

        mockMvc.perform(
                getAs("10")
                        .param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    // ==========================================
    // 16. USER WITHOUT PROJECT ACCESS
    // ==========================================

    @Test
    void nonMemberReturns404()
            throws Exception {

        mockListingError(
                HttpStatus.NOT_FOUND,
                0,
                10);

        mockMvc.perform(
                getAs("10"))
                .andExpect(status().isNotFound());
    }

    // ==========================================
    // 17. PROJECT DOES NOT EXIST
    // ==========================================

    @Test
    void missingProjectReturns404()
            throws Exception {

        mockListingError(
                HttpStatus.NOT_FOUND,
                0,
                10);

        mockMvc.perform(
                getAs("10"))
                .andExpect(status().isNotFound());
    }

    // ==========================================
    // 18. DISABLED USER
    // ==========================================

    @Test
    void disabledUserReturns401()
            throws Exception {

        mockListingError(
                HttpStatus.UNAUTHORIZED,
                0,
                10);

        mockMvc.perform(
                getAs("10"))
                .andExpect(status().isUnauthorized());
    }

    // ==========================================
    // 19. INVALID PROJECT PATH PARAMETER
    // ==========================================

    @Test
    void invalidProjectIdReturns400()
            throws Exception {

        mockMvc.perform(
                get("/api/projects/invalid/defects")
                        .with(
                                jwt().jwt(builder -> builder.subject("10"))))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(defectService);
    }
}
