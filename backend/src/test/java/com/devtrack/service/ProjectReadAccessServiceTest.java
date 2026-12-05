
package com.devtrack.service;

import com.devtrack.dto.project.ProjectResponse;
import com.devtrack.entity.AppUser;
import com.devtrack.entity.Project;
import com.devtrack.enums.ProjectStatus;
import com.devtrack.enums.Role;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectReadAccessServiceTest {

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private ProjectMemberRepository projectMemberRepository;

    @Mock
    private UserRepository userRepository;

    private ProjectService projectService;

    private static final Long USER_ID = 2L;
    private static final Long PROJECT_ID = 1L;

    @BeforeEach
    void setUp() {
        projectService = new ProjectService(
                projectRepository,
                projectMemberRepository,
                userRepository);
    }

    private AppUser authenticatedUser(Role role) {

        AppUser user = new AppUser();

        ReflectionTestUtils.setField(
                user, "id", USER_ID);

        user.setFullName("Test User");
        user.setEmail("test@example.com");
        user.setRole(role);
        user.setEnabled(true);

        when(userRepository.findById(USER_ID))
                .thenReturn(Optional.of(user));

        return user;
    }

    private Project projectOwnedBy(Long ownerId) {

        AppUser owner = new AppUser();

        ReflectionTestUtils.setField(
                owner, "id", ownerId);

        owner.setFullName("Project Owner");
        owner.setEmail("owner@example.com");
        owner.setRole(Role.PROJECT_MANAGER);
        owner.setEnabled(true);

        Project project = new Project();

        ReflectionTestUtils.setField(
                project, "id", PROJECT_ID);

        project.setProjectKey("DVT");
        project.setName("DevTrack Platform");
        project.setStatus(ProjectStatus.PLANNING);
        project.setCreatedBy(owner);

        return project;
    }

    // ==========================================
    // PROJECT LISTING
    // ==========================================

    @Test
    void administratorCanListAllProjects() {

        authenticatedUser(Role.ADMIN);

        when(projectRepository.findAllByOrderByCreatedAtDesc())
                .thenReturn(
                        List.of(projectOwnedBy(99L)));

        List<ProjectResponse> result = projectService.getMyProjects(USER_ID);

        assertEquals(1, result.size());
        assertEquals("DVT", result.get(0).projectKey());

        verify(projectRepository)
                .findAllByOrderByCreatedAtDesc();

        verify(projectRepository, never())
                .findAccessibleProjects(anyLong());
    }

    @Test
    void developerCanListOnlyAccessibleProjects() {

        authenticatedUser(Role.DEVELOPER);

        when(projectRepository.findAccessibleProjects(USER_ID))
                .thenReturn(
                        List.of(projectOwnedBy(99L)));

        List<ProjectResponse> result = projectService.getMyProjects(USER_ID);

        assertEquals(1, result.size());
        assertEquals("DVT", result.get(0).projectKey());

        verify(projectRepository)
                .findAccessibleProjects(USER_ID);

        verify(projectRepository, never())
                .findAllByOrderByCreatedAtDesc();
    }

    @Test
    void disabledUserCannotListProjects() {

        AppUser user = authenticatedUser(
                Role.DEVELOPER);

        user.setEnabled(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.getMyProjects(
                        USER_ID));

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void unauthenticatedUserCannotListProjects() {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.getMyProjects(
                        null));

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode());

        verifyNoInteractions(
                userRepository,
                projectRepository,
                projectMemberRepository);
    }

    // ==========================================
    // PROJECT DETAIL ACCESS
    // ==========================================

    @Test
    void administratorCanViewAnyProject() {

        authenticatedUser(Role.ADMIN);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(
                        Optional.of(projectOwnedBy(99L)));

        ProjectResponse result = projectService.getProjectById(
                PROJECT_ID,
                USER_ID);

        assertEquals(PROJECT_ID, result.id());
        assertEquals("DVT", result.projectKey());

        verifyNoInteractions(projectMemberRepository);
    }

    @Test
    void creatorCanViewOwnProject() {

        authenticatedUser(Role.PROJECT_MANAGER);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(
                        Optional.of(projectOwnedBy(USER_ID)));

        ProjectResponse result = projectService.getProjectById(
                PROJECT_ID,
                USER_ID);

        assertEquals(PROJECT_ID, result.id());

        verifyNoInteractions(projectMemberRepository);
    }

    @Test
    void activeProjectMemberCanViewProject() {

        authenticatedUser(Role.DEVELOPER);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(
                        Optional.of(projectOwnedBy(99L)));

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                USER_ID))
                .thenReturn(true);

        ProjectResponse result = projectService.getProjectById(
                PROJECT_ID,
                USER_ID);

        assertEquals(PROJECT_ID, result.id());
        assertEquals("DVT", result.projectKey());
    }

    @Test
    void nonMemberCannotViewPrivateProject() {

        authenticatedUser(Role.TESTER);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(
                        Optional.of(projectOwnedBy(99L)));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.getProjectById(
                        PROJECT_ID,
                        USER_ID));

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verify(projectMemberRepository)
                .existsByProject_IdAndUser_IdAndActiveTrue(
                        PROJECT_ID,
                        USER_ID);
    }

    @Test
    void inactiveMembershipDoesNotGrantAccess() {

        authenticatedUser(Role.DEVELOPER);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(
                        Optional.of(projectOwnedBy(99L)));

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                USER_ID))
                .thenReturn(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.getProjectById(
                        PROJECT_ID,
                        USER_ID));

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode());
    }

    @Test
    void missingProjectReturns404() {

        authenticatedUser(Role.DEVELOPER);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.getProjectById(
                        PROJECT_ID,
                        USER_ID));

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verifyNoInteractions(projectMemberRepository);
    }

    @Test
    void invalidProjectIdReturns404() {

        authenticatedUser(Role.DEVELOPER);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.getProjectById(
                        -1L,
                        USER_ID));

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void disabledUserCannotViewProject() {

        AppUser user = authenticatedUser(
                Role.DEVELOPER);

        user.setEnabled(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.getProjectById(
                        PROJECT_ID,
                        USER_ID));

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void unauthenticatedUserCannotViewProject() {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.getProjectById(
                        PROJECT_ID,
                        null));

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode());

        verifyNoInteractions(
                userRepository,
                projectRepository,
                projectMemberRepository);
    }
}
