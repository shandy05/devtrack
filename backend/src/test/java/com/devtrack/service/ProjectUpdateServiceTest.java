
package com.devtrack.service;

import com.devtrack.dto.project.ProjectResponse;
import com.devtrack.dto.project.ProjectUpdateRequest;
import com.devtrack.entity.AppUser;
import com.devtrack.entity.Project;
import com.devtrack.enums.Role;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class ProjectUpdateServiceTest {

    private static final Long USER_ID = 2L;
    private static final Long PROJECT_ID = 7L;

    private ProjectRepository projectRepository;
    private ProjectMemberRepository memberRepository;
    private UserRepository userRepository;

    private ProjectService projectService;

    @BeforeEach
    void setUp() {
        projectRepository = mock(
                ProjectRepository.class);

        memberRepository = mock(
                ProjectMemberRepository.class);

        userRepository = mock(
                UserRepository.class);

        projectService = new ProjectService(
                projectRepository,
                memberRepository,
                userRepository);
    }

    // ==========================================
    // TEST FIXTURES
    // ==========================================

    private AppUser givenActiveUser(Role role) {
        AppUser user = mock(AppUser.class);

        when(userRepository.findById(USER_ID))
                .thenReturn(Optional.of(user));

        when(user.isEnabled())
                .thenReturn(true);

        when(user.getId())
                .thenReturn(USER_ID);

        when(user.getRole())
                .thenReturn(role);

        when(user.getFullName())
                .thenReturn("Test Project Manager");

        return user;
    }

    private Project givenProject(AppUser creator) {
        Project project = mock(Project.class);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(Optional.of(project));

        when(project.getId())
                .thenReturn(PROJECT_ID);

        when(project.getCreatedBy())
                .thenReturn(creator);

        when(project.getProjectKey())
                .thenReturn("DEVTRACK");

        when(project.getName())
                .thenReturn("Existing Project");

        when(projectRepository.save(project))
                .thenReturn(project);

        return project;
    }

    private AppUser anotherCreator() {
        AppUser creator = mock(AppUser.class);

        when(creator.getId())
                .thenReturn(99L);

        when(creator.getFullName())
                .thenReturn("Other Project Manager");

        return creator;
    }

    private ProjectUpdateRequest validRequest() {
        return new ProjectUpdateRequest(
                " Updated Project ",
                " Updated description ",
                LocalDate.of(2027, 1, 1),
                LocalDate.of(2027, 6, 30));
    }

    private void assertStatus(
            HttpStatus expected,
            Runnable action) {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                action::run);

        assertEquals(
                expected,
                exception.getStatusCode());
    }

    // ==========================================
    // 1. CREATOR CAN UPDATE
    // ==========================================

    @Test
    void creatorWithProjectManagerRoleCanUpdate() {
        AppUser creator = givenActiveUser(
                Role.PROJECT_MANAGER);

        Project project = givenProject(creator);

        ProjectResponse response = projectService.updateProject(
                PROJECT_ID,
                validRequest(),
                USER_ID);

        assertNotNull(response);
        assertEquals(PROJECT_ID, response.id());

        verify(project).setName(
                "Updated Project");

        verify(project).setDescription(
                "Updated description");

        verify(project).setStartDate(
                LocalDate.of(2027, 1, 1));

        verify(project).setTargetEndDate(
                LocalDate.of(2027, 6, 30));

        verify(projectRepository).save(project);

        // Immutable project fields are untouched.

        verify(project, never()).setProjectKey(
                anyString());
    }

    // ==========================================
    // 2. ADMIN CAN UPDATE ANY PROJECT
    // ==========================================

    @Test
    void administratorCanUpdateAnotherUsersProject() {
        givenActiveUser(Role.ADMIN);

        Project project = givenProject(
                anotherCreator());

        projectService.updateProject(
                PROJECT_ID,
                validRequest(),
                USER_ID);

        verify(project).setName(
                "Updated Project");

        verify(projectRepository).save(project);
    }

    // ==========================================
    // 3. DEVELOPER CANNOT UPDATE
    // ==========================================

    @Test
    void activeDeveloperMemberCannotUpdateProject() {
        givenActiveUser(Role.DEVELOPER);

        Project project = givenProject(
                anotherCreator());

        when(
                memberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                USER_ID))
                .thenReturn(true);

        assertStatus(
                HttpStatus.FORBIDDEN,
                () -> projectService.updateProject(
                        PROJECT_ID,
                        validRequest(),
                        USER_ID));

        verify(projectRepository, never())
                .save(project);
    }

    // ==========================================
    // 4. NONMEMBER CANNOT DISCOVER PROJECT
    // ==========================================

    @Test
    void nonMemberReceivesNotFound() {
        givenActiveUser(Role.PROJECT_MANAGER);

        Project project = givenProject(
                anotherCreator());

        assertStatus(
                HttpStatus.NOT_FOUND,
                () -> projectService.updateProject(
                        PROJECT_ID,
                        validRequest(),
                        USER_ID));

        verify(projectRepository, never())
                .save(project);
    }

    // ==========================================
    // 5. NONCREATOR PM MEMBER CANNOT EDIT
    // ==========================================

    @Test
    void nonCreatorProjectManagerMemberCannotEdit() {
        givenActiveUser(Role.PROJECT_MANAGER);

        Project project = givenProject(
                anotherCreator());

        when(
                memberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                USER_ID))
                .thenReturn(true);

        assertStatus(
                HttpStatus.FORBIDDEN,
                () -> projectService.updateProject(
                        PROJECT_ID,
                        validRequest(),
                        USER_ID));

        verify(projectRepository, never())
                .save(project);
    }

    // ==========================================
    // 6. INACTIVE USER IS REJECTED
    // ==========================================

    @Test
    void inactiveUserCannotUpdateProject() {
        AppUser inactiveUser = mock(
                AppUser.class);

        when(userRepository.findById(USER_ID))
                .thenReturn(Optional.of(inactiveUser));

        when(inactiveUser.isEnabled())
                .thenReturn(false);

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> projectService.updateProject(
                        PROJECT_ID,
                        validRequest(),
                        USER_ID));

        verify(projectRepository, never())
                .save(any(Project.class));
    }

    // ==========================================
    // 7. BLANK NAME IS REJECTED
    // ==========================================

    @Test
    void blankProjectNameIsRejected() {
        AppUser creator = givenActiveUser(
                Role.PROJECT_MANAGER);

        Project project = givenProject(creator);

        ProjectUpdateRequest request = new ProjectUpdateRequest(
                " ",
                null,
                null,
                null);

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> projectService.updateProject(
                        PROJECT_ID,
                        request,
                        USER_ID));

        verify(projectRepository, never())
                .save(project);
    }

    // ==========================================
    // 8. INVALID DATES ARE REJECTED
    // ==========================================

    @Test
    void endDateBeforeStartDateIsRejected() {
        AppUser creator = givenActiveUser(
                Role.PROJECT_MANAGER);

        Project project = givenProject(creator);

        ProjectUpdateRequest request = new ProjectUpdateRequest(
                "Updated Project",
                null,
                LocalDate.of(2027, 6, 30),
                LocalDate.of(2027, 1, 1));

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> projectService.updateProject(
                        PROJECT_ID,
                        request,
                        USER_ID));

        verify(projectRepository, never())
                .save(project);
    }

    // ==========================================
    // 9. LONG DESCRIPTION IS REJECTED
    // ==========================================

    @Test
    void longDescriptionIsRejected() {
        AppUser creator = givenActiveUser(
                Role.PROJECT_MANAGER);

        Project project = givenProject(creator);

        ProjectUpdateRequest request = new ProjectUpdateRequest(
                "Updated Project",
                "A".repeat(2001),
                null,
                null);

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> projectService.updateProject(
                        PROJECT_ID,
                        request,
                        USER_ID));

        verify(projectRepository, never())
                .save(project);
    }

    // ==========================================
    // 10. INVALID ID IS REJECTED
    // ==========================================

    @Test
    void invalidProjectIdReturnsNotFound() {
        givenActiveUser(Role.ADMIN);

        assertStatus(
                HttpStatus.NOT_FOUND,
                () -> projectService.updateProject(
                        -1L,
                        validRequest(),
                        USER_ID));

        verify(projectRepository, never())
                .save(any(Project.class));
    }

    // ==========================================
    // 11. NULL REQUEST IS REJECTED
    // ==========================================

    @Test
    void nullRequestIsRejected() {
        AppUser creator = givenActiveUser(
                Role.PROJECT_MANAGER);

        Project project = givenProject(creator);

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> projectService.updateProject(
                        PROJECT_ID,
                        null,
                        USER_ID));

        verify(projectRepository, never())
                .save(project);
    }

    // ==========================================
    // 12. ROLE CHANGE REVOKES EDIT ACCESS
    // ==========================================

    @Test
    void creatorWithoutManagerRoleCannotUpdate() {
        AppUser creator = givenActiveUser(
                Role.DEVELOPER);

        Project project = givenProject(creator);

        assertStatus(
                HttpStatus.FORBIDDEN,
                () -> projectService.updateProject(
                        PROJECT_ID,
                        validRequest(),
                        USER_ID));

        verify(projectRepository, never())
                .save(project);
    }
}
