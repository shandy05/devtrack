
package com.devtrack.controller;


import com.devtrack.repository.UserRepository;
import com.devtrack.config.SecurityConfig;
import com.devtrack.dto.project.ProjectMemberResponse;
import com.devtrack.enums.ProjectMemberRole;
import com.devtrack.service.ProjectMemberService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.Mockito.*;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProjectMemberController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = UserRepository.class)
class ProjectMemberListingControllerSecurityTest {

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
    // TEST DATA
    // ==========================================

    private ProjectMemberResponse managerResponse() {

        return new ProjectMemberResponse(
                1L,
                PROJECT_ID,
                "DVT",
                MANAGER_ID,
                "Test Project Manager",
                "manager@example.com",
                ProjectMemberRole.PROJECT_MANAGER,
                true,
                OffsetDateTime.parse(
                        "2026-12-01T15:42:22Z"));
    }

    private ProjectMemberResponse developerResponse() {

        return new ProjectMemberResponse(
                2L,
                PROJECT_ID,
                "DVT",
                DEVELOPER_ID,
                "Test Developer",
                "developer@example.com",
                ProjectMemberRole.DEVELOPER,
                true,
                OffsetDateTime.parse(
                        "2026-12-01T16:02:43Z"));
    }

    // ==========================================
    // 1. MISSING JWT
    // ==========================================

    @Test
    void listingWithoutJwtReturns401()
            throws Exception {

        mockMvc.perform(
                get("/api/projects/1/members"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(projectMemberService);
    }

    // ==========================================
    // 2. PROJECT MANAGER ACCESS
    // ==========================================

    @Test
    void managerCanListProjectMembers()
            throws Exception {

        when(projectMemberService.getProjectMembers(
                PROJECT_ID,
                MANAGER_ID)).thenReturn(
                        List.of(
                                managerResponse(),
                                developerResponse()));

        mockMvc.perform(
                get("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("2"))))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.length()").value(2))
                .andExpect(
                        jsonPath("$[0].membershipId").value(1))
                .andExpect(
                        jsonPath("$[0].projectKey").value("DVT"))
                .andExpect(
                        jsonPath("$[0].memberRole")
                                .value("PROJECT_MANAGER"))
                .andExpect(
                        jsonPath("$[1].membershipId").value(2))
                .andExpect(
                        jsonPath("$[1].memberRole")
                                .value("DEVELOPER"))
                .andExpect(
                        jsonPath("$[1].active").value(true));

        verify(projectMemberService)
                .getProjectMembers(
                        PROJECT_ID,
                        MANAGER_ID);
    }

    // ==========================================
    // 3. ACTIVE DEVELOPER ACCESS
    // ==========================================

    @Test
    void activeDeveloperCanListProjectMembers()
            throws Exception {

        when(projectMemberService.getProjectMembers(
                PROJECT_ID,
                DEVELOPER_ID)).thenReturn(
                        List.of(developerResponse()));

        mockMvc.perform(
                get("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("3"))))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$[0].userId").value(3))
                .andExpect(
                        jsonPath("$[0].memberRole")
                                .value("DEVELOPER"));

        verify(projectMemberService)
                .getProjectMembers(
                        PROJECT_ID,
                        DEVELOPER_ID);
    }

    // ==========================================
    // 4. UNAUTHORIZED NON-MEMBER
    // ==========================================

    @Test
    void nonMemberReceives404()
            throws Exception {

        when(projectMemberService.getProjectMembers(
                PROJECT_ID,
                DEVELOPER_ID)).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Project not found"));

        mockMvc.perform(
                get("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("3"))))
                .andExpect(status().isNotFound());

        verify(projectMemberService)
                .getProjectMembers(
                        PROJECT_ID,
                        DEVELOPER_ID);
    }

    // ==========================================
    // 5. DISABLED USER
    // ==========================================

    @Test
    void disabledUserReceives401()
            throws Exception {

        when(projectMemberService.getProjectMembers(
                PROJECT_ID,
                DEVELOPER_ID)).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Invalid or inactive account"));

        mockMvc.perform(
                get("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("3"))))
                .andExpect(status().isUnauthorized());

        verify(projectMemberService)
                .getProjectMembers(
                        PROJECT_ID,
                        DEVELOPER_ID);
    }

    // ==========================================
    // 6. EMPTY MEMBER LIST
    // ==========================================

    @Test
    void authorizedEmptyMemberListReturns200()
            throws Exception {

        when(projectMemberService.getProjectMembers(
                PROJECT_ID,
                MANAGER_ID)).thenReturn(List.of());

        mockMvc.perform(
                get("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("2"))))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.length()").value(0));

        verify(projectMemberService)
                .getProjectMembers(
                        PROJECT_ID,
                        MANAGER_ID);
    }

    // ==========================================
    // 7. INVALID JWT SUBJECT
    // ==========================================

    @Test
    void invalidJwtSubjectReturns401()
            throws Exception {

        mockMvc.perform(
                get("/api/projects/1/members")
                        .with(jwt().jwt(
                                builder -> builder.subject("invalid-id"))))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(projectMemberService);
    }
}
