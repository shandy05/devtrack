
package com.devtrack.controller;


import com.devtrack.repository.UserRepository;
import com.devtrack.config.SecurityConfig;
import com.devtrack.dto.project.AddProjectMemberRequest;
import com.devtrack.dto.project.ProjectMemberResponse;
import com.devtrack.enums.ProjectMemberRole;
import com.devtrack.service.ProjectMemberService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProjectMemberController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = UserRepository.class)
class ProjectMemberControllerSecurityTest {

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
    private static final Long MANAGER_ID = 2L;
    private static final Long DEVELOPER_ID = 3L;

    // ==========================================
    // TEST HELPERS
    // ==========================================

    private String validRequestJson() {
        return """
                {
                  "userId": 3,
                  "memberRole": "DEVELOPER"
                }
                """;
    }

    private ProjectMemberResponse sampleResponse() {

        return new ProjectMemberResponse(
                10L,
                PROJECT_ID,
                "DVT",
                DEVELOPER_ID,
                "Test Developer",
                "developer@example.com",
                ProjectMemberRole.DEVELOPER,
                true,
                OffsetDateTime.parse(
                        "2026-12-01T16:00:00Z"));
    }

    // ==========================================
    // 1. AUTHENTICATION REQUIRED
    // ==========================================

    @Test
    void assignmentWithoutJwtReturns401()
            throws Exception {

        mockMvc.perform(
                post("/api/projects/1/members")
                        .contentType(
                                MediaType.APPLICATION_JSON)
                        .content(validRequestJson()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(projectMemberService);
    }

    // ==========================================
    // 2. SUCCESSFUL ASSIGNMENT
    // ==========================================

    @Test
    void authorizedManagerCanAssignDeveloper()
            throws Exception {

        when(projectMemberService.addMember(
                eq(PROJECT_ID),
                any(AddProjectMemberRequest.class),
                eq(MANAGER_ID))).thenReturn(sampleResponse());

        mockMvc.perform(
                post("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("2")))
                        .contentType(
                                MediaType.APPLICATION_JSON)
                        .content(validRequestJson()))
                .andExpect(status().isCreated())
                .andExpect(
                        jsonPath("$.membershipId").value(10))
                .andExpect(
                        jsonPath("$.projectId").value(1))
                .andExpect(
                        jsonPath("$.projectKey").value("DVT"))
                .andExpect(
                        jsonPath("$.userId").value(3))
                .andExpect(
                        jsonPath("$.memberRole").value("DEVELOPER"))
                .andExpect(
                        jsonPath("$.active").value(true));

        verify(projectMemberService).addMember(
                eq(PROJECT_ID),
                any(AddProjectMemberRequest.class),
                eq(MANAGER_ID));
    }

    // ==========================================
    // 3. DUPLICATE MEMBERSHIP
    // ==========================================

    @Test
    void duplicateMembershipReturns409()
            throws Exception {

        when(projectMemberService.addMember(
                eq(PROJECT_ID),
                any(AddProjectMemberRequest.class),
                eq(MANAGER_ID))).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "User is already an active project member"));

        mockMvc.perform(
                post("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("2")))
                        .contentType(
                                MediaType.APPLICATION_JSON)
                        .content(validRequestJson()))
                .andExpect(status().isConflict());

        verify(projectMemberService).addMember(
                eq(PROJECT_ID),
                any(AddProjectMemberRequest.class),
                eq(MANAGER_ID));
    }

    // ==========================================
    // 4. DEVELOPER CANNOT ASSIGN MEMBERS
    // ==========================================

    @Test
    void developerAssignmentReturns403()
            throws Exception {

        when(projectMemberService.addMember(
                eq(PROJECT_ID),
                any(AddProjectMemberRequest.class),
                eq(DEVELOPER_ID))).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.FORBIDDEN,
                                "You cannot manage this project's members"));

        mockMvc.perform(
                post("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("3")))
                        .contentType(
                                MediaType.APPLICATION_JSON)
                        .content(validRequestJson()))
                .andExpect(status().isForbidden());
    }

    // ==========================================
    // 5. UNAUTHORIZED PROJECT MANAGER
    // ==========================================

    @Test
    void managerWithoutProjectAccessReturns403()
            throws Exception {

        when(projectMemberService.addMember(
                eq(PROJECT_ID),
                any(AddProjectMemberRequest.class),
                eq(MANAGER_ID))).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.FORBIDDEN,
                                "Project management permission required"));

        mockMvc.perform(
                post("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("2")))
                        .contentType(
                                MediaType.APPLICATION_JSON)
                        .content(validRequestJson()))
                .andExpect(status().isForbidden());
    }

    // ==========================================
    // 6. MISSING PROJECT
    // ==========================================

    @Test
    void missingProjectReturns404()
            throws Exception {

        when(projectMemberService.addMember(
                eq(PROJECT_ID),
                any(AddProjectMemberRequest.class),
                eq(MANAGER_ID))).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Project not found"));

        mockMvc.perform(
                post("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("2")))
                        .contentType(
                                MediaType.APPLICATION_JSON)
                        .content(validRequestJson()))
                .andExpect(status().isNotFound());
    }

    // ==========================================
    // 7. ARCHIVED PROJECT
    // ==========================================

    @Test
    void archivedProjectReturns409()
            throws Exception {

        when(projectMemberService.addMember(
                eq(PROJECT_ID),
                any(AddProjectMemberRequest.class),
                eq(MANAGER_ID))).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "Cannot add members to an archived project"));

        mockMvc.perform(
                post("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("2")))
                        .contentType(
                                MediaType.APPLICATION_JSON)
                        .content(validRequestJson()))
                .andExpect(status().isConflict());
    }

    // ==========================================
    // 8. INVALID USER ID
    // ==========================================

    @Test
    void invalidTargetUserIdReturns400()
            throws Exception {

        String invalidJson = """
                {
                  "userId": 0,
                  "memberRole": "DEVELOPER"
                }
                """;

        mockMvc.perform(
                post("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("2")))
                        .contentType(
                                MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(projectMemberService);
    }

    // ==========================================
    // 9. MISSING MEMBER ROLE
    // ==========================================

    @Test
    void missingMemberRoleReturns400()
            throws Exception {

        String invalidJson = """
                {
                  "userId": 3
                }
                """;

        mockMvc.perform(
                post("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("2")))
                        .contentType(
                                MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(projectMemberService);
    }

    // ==========================================
    // 10. INVALID MEMBER ROLE
    // ==========================================

    @Test
    void invalidMemberRoleReturns400()
            throws Exception {

        String invalidJson = """
                {
                  "userId": 3,
                  "memberRole": "SUPER_ADMIN"
                }
                """;

        mockMvc.perform(
                post("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("2")))
                        .contentType(
                                MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(projectMemberService);
    }

    // ==========================================
    // 11. INVALID JWT SUBJECT
    // ==========================================

    @Test
    void invalidJwtSubjectReturns401()
            throws Exception {

        mockMvc.perform(
                post("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("invalid")))
                        .contentType(
                                MediaType.APPLICATION_JSON)
                        .content(validRequestJson()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(projectMemberService);
    }

    // ==========================================
    // 12. DENIED ENDPOINT
    // ==========================================

    @Test
    void unapprovedEndpointReturns403()
            throws Exception {

        mockMvc.perform(
                get("/api/internal/restricted")
                        .with(jwt().jwt(
                                builder -> builder.subject("2"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(projectMemberService);
    }
}
