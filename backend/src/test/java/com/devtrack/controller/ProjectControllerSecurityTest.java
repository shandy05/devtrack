
package com.devtrack.controller;


import com.devtrack.repository.UserRepository;
import com.devtrack.config.SecurityConfig;
import com.devtrack.dto.project.ProjectCreateRequest;
import com.devtrack.dto.project.ProjectResponse;
import com.devtrack.enums.ProjectStatus;
import com.devtrack.service.ProjectService;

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

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ProjectController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = UserRepository.class)
class ProjectControllerSecurityTest {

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
    private ProjectService projectService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private ProjectResponse sampleProject() {

        OffsetDateTime timestamp = OffsetDateTime.parse(
                "2026-12-01T15:42:22Z");

        return new ProjectResponse(
                1L,
                "DVT",
                "DevTrack Platform",
                "Defect tracking and release management",
                ProjectStatus.PLANNING,
                2L,
                "DevTrack Project Manager",
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2027, 3, 1),
                timestamp,
                timestamp);
    }

    private String validProjectJson() {
        return """
                {
                  "projectKey": "DVT",
                  "name": "DevTrack Platform",
                  "description": "Defect tracking and release management",
                  "startDate": "2026-12-01",
                  "targetEndDate": "2027-03-01"
                }
                """;
    }

    // ==========================================
    // UNAUTHENTICATED REQUESTS
    // ==========================================

    @Test
    void projectListingWithoutJwtReturns401()
            throws Exception {

        mockMvc.perform(
                get("/api/projects")).andExpect(status().isUnauthorized());

        verifyNoInteractions(projectService);
    }

    @Test
    void projectDetailsWithoutJwtReturns401()
            throws Exception {

        mockMvc.perform(
                get("/api/projects/1")).andExpect(status().isUnauthorized());

        verifyNoInteractions(projectService);
    }

    @Test
    void projectCreationWithoutJwtReturns401()
            throws Exception {

        mockMvc.perform(
                post("/api/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validProjectJson()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(projectService);
    }

    // ==========================================
    // PROJECT LISTING
    // ==========================================

    @Test
    void authenticatedUserCanListAccessibleProjects()
            throws Exception {

        when(projectService.getMyProjects(2L))
                .thenReturn(
                        List.of(sampleProject()));

        mockMvc.perform(
                get("/api/projects")
                        .with(jwt().jwt(
                                builder -> builder.subject("2"))))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$[0].id").value(1))
                .andExpect(
                        jsonPath("$[0].projectKey").value("DVT"))
                .andExpect(
                        jsonPath("$[0].status").value("PLANNING"));

        verify(projectService).getMyProjects(2L);
    }

    // ==========================================
    // PROJECT DETAILS
    // ==========================================

    @Test
    void authorizedUserCanViewProject()
            throws Exception {

        when(projectService.getProjectById(1L, 2L))
                .thenReturn(sampleProject());

        mockMvc.perform(
                get("/api/projects/1")
                        .with(jwt().jwt(
                                builder -> builder.subject("2"))))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.id").value(1))
                .andExpect(
                        jsonPath("$.projectKey").value("DVT"))
                .andExpect(
                        jsonPath("$.createdById").value(2));

        verify(projectService).getProjectById(
                1L, 2L);
    }

    @Test
    void nonMemberReceives404()
            throws Exception {

        when(projectService.getProjectById(1L, 3L))
                .thenThrow(
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Project not found"));

        mockMvc.perform(
                get("/api/projects/1")
                        .with(jwt().jwt(
                                builder -> builder.subject("3"))))
                .andExpect(status().isNotFound());

        verify(projectService).getProjectById(
                1L, 3L);
    }

    // ==========================================
    // PROJECT CREATION
    // ==========================================

    @Test
    void authorizedManagerCanCreateProject()
            throws Exception {

        when(projectService.createProject(
                any(ProjectCreateRequest.class),
                eq(2L))).thenReturn(sampleProject());

        mockMvc.perform(
                post("/api/projects")
                        .with(jwt().jwt(
                                builder -> builder.subject("2")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validProjectJson()))
                .andExpect(status().isCreated())
                .andExpect(
                        jsonPath("$.id").value(1))
                .andExpect(
                        jsonPath("$.projectKey").value("DVT"))
                .andExpect(
                        jsonPath("$.status").value("PLANNING"));

        verify(projectService).createProject(
                any(ProjectCreateRequest.class),
                eq(2L));
    }

    @Test
    void developerCreationForbiddenByService()
            throws Exception {

        when(projectService.createProject(
                any(ProjectCreateRequest.class),
                eq(3L))).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.FORBIDDEN,
                                "Insufficient permissions"));

        mockMvc.perform(
                post("/api/projects")
                        .with(jwt().jwt(
                                builder -> builder.subject("3")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validProjectJson()))
                .andExpect(status().isForbidden());

        verify(projectService).createProject(
                any(ProjectCreateRequest.class),
                eq(3L));
    }

    // ==========================================
    // INVALID AUTHENTICATION ID
    // ==========================================

    @Test
    void invalidJwtSubjectReturns401()
            throws Exception {

        mockMvc.perform(
                get("/api/projects")
                        .with(jwt().jwt(
                                builder -> builder.subject("invalid-id"))))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(projectService);
    }

    // ==========================================
    // DENIED ENDPOINT
    // ==========================================

    @Test
    void unapprovedEndpointReturns403()
            throws Exception {

        mockMvc.perform(
                get("/api/internal/restricted")
                        .with(jwt().jwt(
                                builder -> builder.subject("2"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(projectService);
    }
}
