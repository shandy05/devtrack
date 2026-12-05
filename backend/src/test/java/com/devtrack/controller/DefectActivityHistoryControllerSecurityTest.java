
package com.devtrack.controller;


import com.devtrack.repository.UserRepository;
import com.devtrack.config.SecurityConfig;
import com.devtrack.dto.defect.DefectActivityResponse;
import com.devtrack.enums.DefectActivityType;
import com.devtrack.enums.DefectStatus;
import com.devtrack.service.DefectActivityHistoryService;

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

@WebMvcTest(DefectActivityHistoryController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = UserRepository.class)
class DefectActivityHistoryControllerSecurityTest {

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
    private DefectActivityHistoryService activityService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static final Long PROJECT_ID = 1L;
    private static final Long DEFECT_ID = 312L;
    private static final Long USER_ID = 10L;

    private static final String ENDPOINT = "/api/projects/1/defects/312/activities";

    // ==========================================
    // TEST HELPERS
    // ==========================================

    private MockHttpServletRequestBuilder getAs(
            String jwtSubject,
            String url) {

        return get(url)
                .with(
                        jwt().jwt(builder -> builder.subject(jwtSubject)));
    }

    private DefectActivityResponse sampleActivity() {

        return new DefectActivityResponse(
                77L,
                DEFECT_ID,
                10L,
                "Test Developer",
                DefectActivityType.STATUS_CHANGED,
                DefectStatus.ASSIGNED,
                DefectStatus.IN_PROGRESS,
                20L,
                "Previous Developer",
                21L,
                "New Developer",
                OffsetDateTime.parse(
                        "2026-12-02T07:52:27Z"));
    }

    private Page<DefectActivityResponse> samplePage(
            int page,
            int size,
            long total) {

        return new PageImpl<>(
                List.of(sampleActivity()),
                PageRequest.of(page, size),
                total);
    }

    private void mockSuccess(
            int page,
            int size,
            Page<DefectActivityResponse> result) {

        when(
                activityService.getDefectActivities(
                        PROJECT_ID,
                        DEFECT_ID,
                        page,
                        size,
                        USER_ID))
                .thenReturn(result);
    }

    private void mockError(
            HttpStatus errorStatus,
            int page,
            int size) {

        when(
                activityService.getDefectActivities(
                        PROJECT_ID,
                        DEFECT_ID,
                        page,
                        size,
                        USER_ID))
                .thenThrow(
                        new ResponseStatusException(
                                errorStatus,
                                "Activity history request rejected"));
    }

    private void assertServiceError(
            HttpStatus errorStatus,
            int page,
            int size,
            String url) throws Exception {

        mockError(errorStatus, page, size);

        mockMvc.perform(
                getAs("10", url))
                .andExpect(
                        status().is(errorStatus.value()));

        verify(activityService)
                .getDefectActivities(
                        PROJECT_ID,
                        DEFECT_ID,
                        page,
                        size,
                        USER_ID);
    }

    // ==========================================
    // 1. SUCCESSFUL ACTIVITY RETRIEVAL
    // ==========================================

    @Test
    void authenticatedUserCanReadActivities()
            throws Exception {

        mockSuccess(
                0,
                10,
                samplePage(0, 10, 1));

        mockMvc.perform(
                getAs("10", ENDPOINT))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.content[0].id").value(77))
                .andExpect(
                        jsonPath("$.content[0].defectId")
                                .value(312))
                .andExpect(
                        jsonPath("$.content[0].actorId")
                                .value(10))
                .andExpect(
                        jsonPath("$.content[0].actorName")
                                .value("Test Developer"))
                .andExpect(
                        jsonPath("$.content[0].eventType")
                                .value("STATUS_CHANGED"))
                .andExpect(
                        jsonPath("$.content[0].oldStatus")
                                .value("ASSIGNED"))
                .andExpect(
                        jsonPath("$.content[0].newStatus")
                                .value("IN_PROGRESS"))
                .andExpect(
                        jsonPath("$.content[0].oldAssigneeId")
                                .value(20))
                .andExpect(
                        jsonPath("$.content[0].newAssigneeId")
                                .value(21))
                .andExpect(
                        jsonPath("$.content[0].occurredAt")
                                .isNotEmpty())
                .andExpect(
                        jsonPath("$.totalElements").value(1))
                .andExpect(
                        jsonPath("$.number").value(0));

        verify(activityService)
                .getDefectActivities(
                        PROJECT_ID,
                        DEFECT_ID,
                        0,
                        10,
                        USER_ID);
    }

    // ==========================================
    // 2. CUSTOM PAGINATION
    // ==========================================

    @Test
    void paginationParametersAreForwarded()
            throws Exception {

        mockSuccess(
                1,
                2,
                samplePage(1, 2, 3));

        mockMvc.perform(
                getAs(
                        "10",
                        ENDPOINT + "?page=1&size=2"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.number").value(1))
                .andExpect(
                        jsonPath("$.size").value(2))
                .andExpect(
                        jsonPath("$.totalElements").value(3))
                .andExpect(
                        jsonPath("$.totalPages").value(2));

        verify(activityService)
                .getDefectActivities(
                        PROJECT_ID,
                        DEFECT_ID,
                        1,
                        2,
                        USER_ID);
    }

    // ==========================================
    // 3. EMPTY HISTORY
    // ==========================================

    @Test
    void emptyHistoryReturns200()
            throws Exception {

        mockSuccess(
                0,
                10,
                Page.empty(PageRequest.of(0, 10)));

        mockMvc.perform(
                getAs("10", ENDPOINT))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.content").isEmpty())
                .andExpect(
                        jsonPath("$.totalElements").value(0));
    }

    // ==========================================
    // 4. MISSING JWT
    // ==========================================

    @Test
    void missingJwtReturns401()
            throws Exception {

        mockMvc.perform(
                get(ENDPOINT))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(activityService);
    }

    // ==========================================
    // 5. INVALID JWT SUBJECT
    // ==========================================

    @Test
    void invalidJwtSubjectReturns401()
            throws Exception {

        mockMvc.perform(
                getAs("not-a-number", ENDPOINT))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(activityService);
    }

    // ==========================================
    // 6. ZERO JWT SUBJECT
    // ==========================================

    @Test
    void zeroJwtSubjectReturns401()
            throws Exception {

        mockMvc.perform(
                getAs("0", ENDPOINT))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(activityService);
    }

    // ==========================================
    // 7. INVALID PROJECT PATH
    // ==========================================

    @Test
    void nonNumericProjectIdReturns400()
            throws Exception {

        mockMvc.perform(
                getAs(
                        "10",
                        "/api/projects/invalid/defects/312/activities"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(activityService);
    }

    // ==========================================
    // 8. INVALID DEFECT PATH
    // ==========================================

    @Test
    void nonNumericDefectIdReturns400()
            throws Exception {

        mockMvc.perform(
                getAs(
                        "10",
                        "/api/projects/1/defects/invalid/activities"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(activityService);
    }

    // ==========================================
    // 9. NON-NUMERIC PAGE
    // ==========================================

    @Test
    void nonNumericPageReturns400()
            throws Exception {

        mockMvc.perform(
                getAs(
                        "10",
                        ENDPOINT + "?page=abc"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(activityService);
    }

    // ==========================================
    // 10. NON-NUMERIC SIZE
    // ==========================================

    @Test
    void nonNumericSizeReturns400()
            throws Exception {

        mockMvc.perform(
                getAs(
                        "10",
                        ENDPOINT + "?size=abc"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(activityService);
    }

    // ==========================================
    // 11. NEGATIVE PAGE
    // ==========================================

    @Test
    void negativePageReturns400()
            throws Exception {

        assertServiceError(
                HttpStatus.BAD_REQUEST,
                -1,
                10,
                ENDPOINT + "?page=-1");
    }

    // ==========================================
    // 12. ZERO PAGE SIZE
    // ==========================================

    @Test
    void zeroSizeReturns400()
            throws Exception {

        assertServiceError(
                HttpStatus.BAD_REQUEST,
                0,
                0,
                ENDPOINT + "?size=0");
    }

    // ==========================================
    // 13. SIZE OVER LIMIT
    // ==========================================

    @Test
    void oversizedPageReturns400()
            throws Exception {

        assertServiceError(
                HttpStatus.BAD_REQUEST,
                0,
                101,
                ENDPOINT + "?size=101");
    }

    // ==========================================
    // 14. DISABLED USER
    // ==========================================

    @Test
    void disabledUserReturns401()
            throws Exception {

        assertServiceError(
                HttpStatus.UNAUTHORIZED,
                0,
                10,
                ENDPOINT);
    }

    // ==========================================
    // 15. MISSING PROJECT
    // ==========================================

    @Test
    void missingProjectReturns404()
            throws Exception {

        assertServiceError(
                HttpStatus.NOT_FOUND,
                0,
                10,
                ENDPOINT);
    }

    // ==========================================
    // 16. NON-MEMBER ACCESS
    // ==========================================

    @Test
    void nonMemberReturns404()
            throws Exception {

        assertServiceError(
                HttpStatus.NOT_FOUND,
                0,
                10,
                ENDPOINT);
    }

    // ==========================================
    // 17. MISSING DEFECT
    // ==========================================

    @Test
    void missingDefectReturns404()
            throws Exception {

        assertServiceError(
                HttpStatus.NOT_FOUND,
                0,
                10,
                ENDPOINT);
    }

    // ==========================================
    // 18. WRONG PROJECT DEFECT
    // ==========================================

    @Test
    void wrongProjectDefectReturns404()
            throws Exception {

        assertServiceError(
                HttpStatus.NOT_FOUND,
                0,
                10,
                ENDPOINT);
    }

    // ==========================================
    // 19. MAXIMUM ALLOWED PAGE SIZE
    // ==========================================

    @Test
    void maximumAllowedPageSizeReturns200()
            throws Exception {

        mockSuccess(
                0,
                100,
                Page.empty(PageRequest.of(0, 100)));

        mockMvc.perform(
                getAs(
                        "10",
                        ENDPOINT + "?size=100"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.size").value(100));

        verify(activityService)
                .getDefectActivities(
                        PROJECT_ID,
                        DEFECT_ID,
                        0,
                        100,
                        USER_ID);
    }
}
