
package com.devtrack.controller;


import com.devtrack.repository.UserRepository;
import com.devtrack.config.SecurityConfig;
import com.devtrack.service.ProjectMemberService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

import static org.mockito.Mockito.*;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProjectMemberController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = UserRepository.class)
class ProjectMemberDeactivationControllerSecurityTest {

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
    private ProjectMemberService projectMemberService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static final Long PROJECT_ID = 1L;
    private static final Long MEMBERSHIP_ID = 2L;

    private static final Long MANAGER_ID = 10L;
    private static final Long ADMIN_ID = 11L;
    private static final Long DEVELOPER_ID = 12L;

    // ==========================================
    // TEST HELPERS
    // ==========================================

    private MockHttpServletRequestBuilder deleteAs(
            String userId) {

        return delete(
                "/api/projects/1/members/2").with(
                        jwt().jwt(
                                builder -> builder.subject(userId)));
    }

    private void mockDeactivationError(
            Long actorId,
            HttpStatus status,
            String message) {

        doThrow(
                new ResponseStatusException(
                        status,
                        message))
                .when(projectMemberService)
                .deactivateMember(
                        PROJECT_ID,
                        MEMBERSHIP_ID,
                        actorId);
    }

    // ==========================================
    // 1. AUTHENTICATION REQUIRED
    // ==========================================

    @Test
    void deactivationWithoutJwtReturns401()
            throws Exception {

        mockMvc.perform(
                delete("/api/projects/1/members/2"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(projectMemberService);
    }

    // ==========================================
    // 2. MANAGER DEACTIVATION
    // ==========================================

    @Test
    void authorizedManagerCanDeactivateMember()
            throws Exception {

        mockMvc.perform(
                deleteAs("10"))
                .andExpect(status().isNoContent());

        verify(projectMemberService)
                .deactivateMember(
                        PROJECT_ID,
                        MEMBERSHIP_ID,
                        MANAGER_ID);
    }

    // ==========================================
    // 3. ADMINISTRATOR DEACTIVATION
    // ==========================================

    @Test
    void administratorCanDeactivateMember()
            throws Exception {

        mockMvc.perform(
                deleteAs("11"))
                .andExpect(status().isNoContent());

        verify(projectMemberService)
                .deactivateMember(
                        PROJECT_ID,
                        MEMBERSHIP_ID,
                        ADMIN_ID);
    }

    // ==========================================
    // 4. DEVELOPER CANNOT DEACTIVATE
    // ==========================================

    @Test
    void developerDeactivationReturns403()
            throws Exception {

        mockDeactivationError(
                DEVELOPER_ID,
                HttpStatus.FORBIDDEN,
                "You cannot manage this project's members");

        mockMvc.perform(
                deleteAs("12"))
                .andExpect(status().isForbidden());

        verify(projectMemberService)
                .deactivateMember(
                        PROJECT_ID,
                        MEMBERSHIP_ID,
                        DEVELOPER_ID);
    }

    // ==========================================
    // 5. MANAGER WITHOUT PROJECT ACCESS
    // ==========================================

    @Test
    void unauthorizedManagerReturns403()
            throws Exception {

        mockDeactivationError(
                MANAGER_ID,
                HttpStatus.FORBIDDEN,
                "You cannot manage this project's members");

        mockMvc.perform(
                deleteAs("10"))
                .andExpect(status().isForbidden());
    }

    // ==========================================
    // 6. MANAGER CANNOT REMOVE OTHER MANAGER
    // ==========================================

    @Test
    void managerCannotRemoveAnotherManager()
            throws Exception {

        mockDeactivationError(
                MANAGER_ID,
                HttpStatus.FORBIDDEN,
                "Only administrators can remove project managers");

        mockMvc.perform(
                deleteAs("10"))
                .andExpect(status().isForbidden());
    }

    // ==========================================
    // 7. PROJECT CREATOR PROTECTION
    // ==========================================

    @Test
    void removingProjectCreatorReturns409()
            throws Exception {

        mockDeactivationError(
                MANAGER_ID,
                HttpStatus.CONFLICT,
                "The project creator cannot be removed");

        mockMvc.perform(
                deleteAs("10"))
                .andExpect(status().isConflict());
    }

    // ==========================================
    // 8. ALREADY INACTIVE MEMBERSHIP
    // ==========================================

    @Test
    void duplicateDeactivationReturns409()
            throws Exception {

        mockDeactivationError(
                MANAGER_ID,
                HttpStatus.CONFLICT,
                "Project membership is already inactive");

        mockMvc.perform(
                deleteAs("10"))
                .andExpect(status().isConflict());

        verify(projectMemberService)
                .deactivateMember(
                        PROJECT_ID,
                        MEMBERSHIP_ID,
                        MANAGER_ID);
    }

    // ==========================================
    // 9. ARCHIVED PROJECT
    // ==========================================

    @Test
    void archivedProjectReturns409()
            throws Exception {

        mockDeactivationError(
                MANAGER_ID,
                HttpStatus.CONFLICT,
                "Cannot modify members of an archived project");

        mockMvc.perform(
                deleteAs("10"))
                .andExpect(status().isConflict());
    }

    // ==========================================
    // 10. MEMBERSHIP NOT FOUND
    // ==========================================

    @Test
    void missingMembershipReturns404()
            throws Exception {

        mockDeactivationError(
                MANAGER_ID,
                HttpStatus.NOT_FOUND,
                "Project membership not found");

        mockMvc.perform(
                deleteAs("10"))
                .andExpect(status().isNotFound());
    }

    // ==========================================
    // 11. INVALID JWT SUBJECT
    // ==========================================

    @Test
    void invalidJwtSubjectReturns401()
            throws Exception {

        mockMvc.perform(
                deleteAs("invalid-user-id"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(projectMemberService);
    }

    // ==========================================
    // 12. UNAPPROVED ENDPOINT
    // ==========================================

    @Test
    void unapprovedEndpointReturns403()
            throws Exception {

        mockMvc.perform(
                get("/api/internal/restricted")
                        .with(
                                jwt().jwt(
                                        builder -> builder.subject("10"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(projectMemberService);
    }
}
