
package com.devtrack.service;

import com.devtrack.dto.project.ProjectCreateRequest;
import com.devtrack.dto.project.ProjectResponse;
import com.devtrack.entity.AppUser;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectMember;
import com.devtrack.enums.ProjectMemberRole;
import com.devtrack.enums.ProjectStatus;
import com.devtrack.enums.Role;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private ProjectMemberRepository projectMemberRepository;

    @Mock
    private UserRepository userRepository;

    private ProjectService projectService;

    private static final Long USER_ID = 2L;

    @BeforeEach
    void setUp() {
        projectService = new ProjectService(
                projectRepository,
                projectMemberRepository,
                userRepository);
    }

    private ProjectCreateRequest validRequest() {
        return new ProjectCreateRequest(
                "DVT",
                "DevTrack Platform",
                "Defect and release management",
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2027, 3, 1));
    }

    private AppUser mockAuthenticatedUser(Role role) {

        AppUser user = new AppUser();

        ReflectionTestUtils.setField(
                user,
                "id",
                USER_ID);

        user.setFullName("Test Project Manager");
        user.setEmail("project.manager@example.com");
        user.setRole(role);
        user.setEnabled(true);

        when(userRepository.findById(USER_ID))
                .thenReturn(Optional.of(user));

        return user;
    }

    private void mockProjectSave() {

        when(projectRepository.save(any(Project.class)))
                .thenAnswer(invocation -> {

                    Project project = invocation.getArgument(0);

                    ReflectionTestUtils.setField(
                            project,
                            "id",
                            1L);

                    return project;
                });
    }

    @Test
    void projectManagerCanCreateProject() {

        AppUser creator = mockAuthenticatedUser(
                Role.PROJECT_MANAGER);

        mockProjectSave();

        ProjectResponse response = projectService.createProject(
                validRequest(),
                USER_ID);

        assertNotNull(response);
        assertEquals(1L, response.id());
        assertEquals("DVT", response.projectKey());
        assertEquals("DevTrack Platform", response.name());
        assertEquals(ProjectStatus.PLANNING, response.status());
        assertEquals(USER_ID, response.createdById());

        ArgumentCaptor<Project> projectCaptor = ArgumentCaptor.forClass(Project.class);

        verify(projectRepository).save(
                projectCaptor.capture());

        Project savedProject = projectCaptor.getValue();

        assertEquals("DVT", savedProject.getProjectKey());
        assertEquals(ProjectStatus.PLANNING,
                savedProject.getStatus());
        assertSame(creator, savedProject.getCreatedBy());

        ArgumentCaptor<ProjectMember> memberCaptor = ArgumentCaptor.forClass(ProjectMember.class);

        verify(projectMemberRepository).save(
                memberCaptor.capture());

        ProjectMember membership = memberCaptor.getValue();

        assertSame(savedProject, membership.getProject());
        assertSame(creator, membership.getUser());
        assertEquals(
                ProjectMemberRole.PROJECT_MANAGER,
                membership.getMemberRole());
        assertTrue(membership.isActive());
    }

    @Test
    void administratorCanCreateProject() {

        mockAuthenticatedUser(Role.ADMIN);
        mockProjectSave();

        ProjectResponse response = projectService.createProject(
                validRequest(),
                USER_ID);

        assertEquals(
                ProjectStatus.PLANNING,
                response.status());

        verify(projectRepository).save(any(Project.class));

        verify(projectMemberRepository).save(
                any(ProjectMember.class));
    }

    @Test
    void unauthenticatedUserCannotCreateProject() {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.createProject(
                        validRequest(),
                        null));

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository,
                userRepository);
    }

    @Test
    void nonexistentUserCannotCreateProject() {

        when(userRepository.findById(USER_ID))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.createProject(
                        validRequest(),
                        USER_ID));

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void disabledUserCannotCreateProject() {

        AppUser user = mockAuthenticatedUser(
                Role.PROJECT_MANAGER);

        user.setEnabled(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.createProject(
                        validRequest(),
                        USER_ID));

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void developerCannotCreateProject() {

        mockAuthenticatedUser(Role.DEVELOPER);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.createProject(
                        validRequest(),
                        USER_ID));

        assertEquals(
                HttpStatus.FORBIDDEN,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void testerCannotCreateProject() {

        mockAuthenticatedUser(Role.TESTER);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.createProject(
                        validRequest(),
                        USER_ID));

        assertEquals(
                HttpStatus.FORBIDDEN,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void duplicateProjectKeyIsRejected() {

        mockAuthenticatedUser(Role.PROJECT_MANAGER);

        when(projectRepository.existsByProjectKeyIgnoreCase("DVT"))
                .thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.createProject(
                        validRequest(),
                        USER_ID));

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode());

        verify(projectRepository, never()).save(
                any(Project.class));

        verifyNoInteractions(projectMemberRepository);
    }

    @Test
    void invalidProjectKeyIsRejected() {

        mockAuthenticatedUser(Role.PROJECT_MANAGER);

        ProjectCreateRequest request = new ProjectCreateRequest(
                "INVALID KEY!",
                "DevTrack Platform",
                null,
                null,
                null);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.createProject(
                        request,
                        USER_ID));

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void shortProjectNameIsRejected() {

        mockAuthenticatedUser(Role.PROJECT_MANAGER);

        ProjectCreateRequest request = new ProjectCreateRequest(
                "DVT",
                "AB",
                null,
                null,
                null);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.createProject(
                        request,
                        USER_ID));

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void longDescriptionIsRejected() {

        mockAuthenticatedUser(Role.PROJECT_MANAGER);

        ProjectCreateRequest request = new ProjectCreateRequest(
                "DVT",
                "DevTrack Platform",
                "A".repeat(2001),
                null,
                null);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.createProject(
                        request,
                        USER_ID));

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void endDateBeforeStartDateIsRejected() {

        mockAuthenticatedUser(Role.PROJECT_MANAGER);

        ProjectCreateRequest request = new ProjectCreateRequest(
                "DVT",
                "DevTrack Platform",
                null,
                LocalDate.of(2027, 3, 1),
                LocalDate.of(2026, 12, 1));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.createProject(
                        request,
                        USER_ID));

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void nullRequestIsRejected() {

        mockAuthenticatedUser(Role.PROJECT_MANAGER);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.createProject(
                        null,
                        USER_ID));

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void projectKeyIsNormalizedToUppercase() {

        mockAuthenticatedUser(Role.PROJECT_MANAGER);
        mockProjectSave();

        ProjectCreateRequest request = new ProjectCreateRequest(
                "devtrack",
                "DevTrack Platform",
                null,
                null,
                null);

        ProjectResponse response = projectService.createProject(
                request,
                USER_ID);

        assertEquals(
                "DEVTRACK",
                response.projectKey());

        verify(projectRepository)
                .existsByProjectKeyIgnoreCase("DEVTRACK");
    }
}
