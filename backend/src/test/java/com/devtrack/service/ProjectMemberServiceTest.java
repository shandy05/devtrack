
package com.devtrack.service;

import com.devtrack.dto.project.AddProjectMemberRequest;
import com.devtrack.dto.project.ProjectMemberResponse;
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

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectMemberServiceTest {

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private ProjectMemberRepository projectMemberRepository;

    @Mock
    private UserRepository userRepository;

    private ProjectMemberService projectMemberService;

    private static final Long PROJECT_ID = 1L;
    private static final Long ACTOR_ID = 2L;
    private static final Long TARGET_ID = 3L;

    @BeforeEach
    void setUp() {

        projectMemberService = new ProjectMemberService(
                projectRepository,
                projectMemberRepository,
                userRepository);
    }

    // ==========================================
    // TEST HELPERS
    // ==========================================

    private AppUser createUser(
            Long id,
            Role role) {

        AppUser user = new AppUser();

        ReflectionTestUtils.setField(
                user,
                "id",
                id);

        user.setFullName("Test User " + id);
        user.setEmail("user" + id + "@example.com");
        user.setRole(role);
        user.setEnabled(true);

        return user;
    }

    private AppUser mockActor(Role role) {

        AppUser actor = createUser(
                ACTOR_ID,
                role);

        when(userRepository.findById(ACTOR_ID))
                .thenReturn(Optional.of(actor));

        return actor;
    }

    private void allowManagerAccess() {

        mockActor(Role.PROJECT_MANAGER);

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                                PROJECT_ID,
                                ACTOR_ID,
                                ProjectMemberRole.PROJECT_MANAGER))
                .thenReturn(true);
    }

    private Project mockProject(
            ProjectStatus status) {

        Project project = new Project();

        ReflectionTestUtils.setField(
                project,
                "id",
                PROJECT_ID);

        project.setProjectKey("DVT");
        project.setName("DevTrack Platform");
        project.setStatus(status);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(Optional.of(project));

        return project;
    }

    private AppUser mockTargetUser(Role role) {

        AppUser user = createUser(
                TARGET_ID,
                role);

        when(userRepository.findById(TARGET_ID))
                .thenReturn(Optional.of(user));

        return user;
    }

    private AddProjectMemberRequest request(
            ProjectMemberRole role) {

        return new AddProjectMemberRequest(
                TARGET_ID,
                role);
    }

    private void mockMembershipSave() {

        when(projectMemberRepository.save(
                any(ProjectMember.class))).thenAnswer(invocation -> {

                    ProjectMember member = invocation.getArgument(0);

                    ReflectionTestUtils.setField(
                            member,
                            "id",
                            10L);

                    ReflectionTestUtils.setField(
                            member,
                            "joinedAt",
                            OffsetDateTime.parse(
                                    "2026-12-01T16:00:00Z"));

                    return member;
                });
    }

    // ==========================================
    // SUCCESSFUL ASSIGNMENT
    // ==========================================

    @Test
    void projectManagerCanAssignDeveloper() {

        allowManagerAccess();

        Project project = mockProject(
                ProjectStatus.ACTIVE);

        AppUser developer = mockTargetUser(
                Role.DEVELOPER);

        mockMembershipSave();

        ProjectMemberResponse response = projectMemberService.addMember(
                PROJECT_ID,
                request(ProjectMemberRole.DEVELOPER),
                ACTOR_ID);

        assertNotNull(response);
        assertEquals(10L, response.membershipId());
        assertEquals(PROJECT_ID, response.projectId());
        assertEquals("DVT", response.projectKey());
        assertEquals(TARGET_ID, response.userId());

        assertEquals(
                ProjectMemberRole.DEVELOPER,
                response.memberRole());

        assertTrue(response.active());
        assertNotNull(response.joinedAt());

        ArgumentCaptor<ProjectMember> captor = ArgumentCaptor.forClass(
                ProjectMember.class);

        verify(projectMemberRepository).save(
                captor.capture());

        ProjectMember savedMember = captor.getValue();

        assertSame(project, savedMember.getProject());
        assertSame(developer, savedMember.getUser());

        assertEquals(
                ProjectMemberRole.DEVELOPER,
                savedMember.getMemberRole());

        assertTrue(savedMember.isActive());
    }

    @Test
    void administratorCanAssignTester() {

        mockActor(Role.ADMIN);
        mockProject(ProjectStatus.ACTIVE);
        mockTargetUser(Role.TESTER);
        mockMembershipSave();

        ProjectMemberResponse response = projectMemberService.addMember(
                PROJECT_ID,
                request(ProjectMemberRole.TESTER),
                ACTOR_ID);

        assertEquals(
                ProjectMemberRole.TESTER,
                response.memberRole());

        verify(projectMemberRepository).save(
                any(ProjectMember.class));

        verify(
                projectMemberRepository,
                never()).existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                        anyLong(),
                        anyLong(),
                        any(ProjectMemberRole.class));
    }

    @Test
    void administratorCanAssignProjectManager() {

        mockActor(Role.ADMIN);
        mockProject(ProjectStatus.ACTIVE);
        mockTargetUser(Role.PROJECT_MANAGER);
        mockMembershipSave();

        ProjectMemberResponse response = projectMemberService.addMember(
                PROJECT_ID,
                request(
                        ProjectMemberRole.PROJECT_MANAGER),
                ACTOR_ID);

        assertEquals(
                ProjectMemberRole.PROJECT_MANAGER,
                response.memberRole());

        assertTrue(response.active());
    }

    // ==========================================
    // AUTHENTICATION
    // ==========================================

    @Test
    void unauthenticatedUserCannotAssignMembers() {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService.addMember(
                        PROJECT_ID,
                        request(ProjectMemberRole.DEVELOPER),
                        null));

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode());

        verifyNoInteractions(
                userRepository,
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void disabledActorCannotAssignMembers() {

        AppUser actor = mockActor(
                Role.PROJECT_MANAGER);

        actor.setEnabled(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService.addMember(
                        PROJECT_ID,
                        request(ProjectMemberRole.DEVELOPER),
                        ACTOR_ID));

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    // ==========================================
    // AUTHORIZATION
    // ==========================================

    @Test
    void developerCannotAssignMembers() {

        mockActor(Role.DEVELOPER);
        mockProject(ProjectStatus.ACTIVE);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService.addMember(
                        PROJECT_ID,
                        request(ProjectMemberRole.DEVELOPER),
                        ACTOR_ID));

        assertEquals(
                HttpStatus.FORBIDDEN,
                exception.getStatusCode());

        verify(
                projectMemberRepository,
                never()).save(any(ProjectMember.class));
    }

    @Test
    void managerWithoutActiveMembershipCannotAssign() {

        mockActor(Role.PROJECT_MANAGER);
        mockProject(ProjectStatus.ACTIVE);

        // The membership permission check returns false.

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService.addMember(
                        PROJECT_ID,
                        request(ProjectMemberRole.DEVELOPER),
                        ACTOR_ID));

        assertEquals(
                HttpStatus.FORBIDDEN,
                exception.getStatusCode());

        verify(
                projectMemberRepository,
                never()).save(any(ProjectMember.class));
    }

    @Test
    void managerCannotPromoteAnotherManager() {

        allowManagerAccess();
        mockProject(ProjectStatus.ACTIVE);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService.addMember(
                        PROJECT_ID,
                        request(
                                ProjectMemberRole.PROJECT_MANAGER),
                        ACTOR_ID));

        assertEquals(
                HttpStatus.FORBIDDEN,
                exception.getStatusCode());

        verify(
                projectMemberRepository,
                never()).save(any(ProjectMember.class));
    }

    // ==========================================
    // PROJECT VALIDATION
    // ==========================================

    @Test
    void invalidProjectIdReturns404() {

        mockActor(Role.ADMIN);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService.addMember(
                        -1L,
                        request(ProjectMemberRole.DEVELOPER),
                        ACTOR_ID));

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void missingProjectReturns404() {

        mockActor(Role.ADMIN);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService.addMember(
                        PROJECT_ID,
                        request(ProjectMemberRole.DEVELOPER),
                        ACTOR_ID));

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verify(
                projectMemberRepository,
                never()).save(any(ProjectMember.class));
    }

    @Test
    void archivedProjectRejectsAssignment() {

        allowManagerAccess();
        mockProject(ProjectStatus.ARCHIVED);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService.addMember(
                        PROJECT_ID,
                        request(ProjectMemberRole.DEVELOPER),
                        ACTOR_ID));

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode());

        verify(
                projectMemberRepository,
                never()).save(any(ProjectMember.class));
    }

    // ==========================================
    // REQUEST AND USER VALIDATION
    // ==========================================

    @Test
    void nullRequestReturns400() {

        allowManagerAccess();
        mockProject(ProjectStatus.ACTIVE);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService.addMember(
                        PROJECT_ID,
                        null,
                        ACTOR_ID));

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode());
    }

    @Test
    void nonexistentTargetUserReturns404() {

        allowManagerAccess();
        mockProject(ProjectStatus.ACTIVE);

        when(userRepository.findById(TARGET_ID))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService.addMember(
                        PROJECT_ID,
                        request(ProjectMemberRole.DEVELOPER),
                        ACTOR_ID));

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode());
    }

    @Test
    void disabledTargetUserCannotBeAssigned() {

        allowManagerAccess();
        mockProject(ProjectStatus.ACTIVE);

        AppUser target = mockTargetUser(
                Role.DEVELOPER);

        target.setEnabled(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService.addMember(
                        PROJECT_ID,
                        request(ProjectMemberRole.DEVELOPER),
                        ACTOR_ID));

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode());

        verify(
                projectMemberRepository,
                never()).save(any(ProjectMember.class));
    }

    @Test
    void mismatchedPlatformRoleReturns400() {

        allowManagerAccess();
        mockProject(ProjectStatus.ACTIVE);
        mockTargetUser(Role.TESTER);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService.addMember(
                        PROJECT_ID,
                        request(ProjectMemberRole.DEVELOPER),
                        ACTOR_ID));

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode());

        verify(
                projectMemberRepository,
                never()).save(any(ProjectMember.class));
    }

    // ==========================================
    // DUPLICATE MEMBERSHIP
    // ==========================================

    @Test
    void duplicateActiveMembershipReturns409() {

        allowManagerAccess();

        Project project = mockProject(
                ProjectStatus.ACTIVE);

        AppUser developer = mockTargetUser(
                Role.DEVELOPER);

        ProjectMember existing = new ProjectMember();

        existing.setProject(project);
        existing.setUser(developer);
        existing.setMemberRole(
                ProjectMemberRole.DEVELOPER);
        existing.setActive(true);

        when(
                projectMemberRepository
                        .findByProject_IdAndUser_Id(
                                PROJECT_ID,
                                TARGET_ID))
                .thenReturn(Optional.of(existing));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService.addMember(
                        PROJECT_ID,
                        request(ProjectMemberRole.DEVELOPER),
                        ACTOR_ID));

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode());

        verify(
                projectMemberRepository,
                never()).save(any(ProjectMember.class));
    }

    // ==========================================
    // REACTIVATE INACTIVE MEMBERSHIP
    // ==========================================

    @Test
    void inactiveMembershipCanBeReactivated() {

        allowManagerAccess();

        Project project = mockProject(
                ProjectStatus.ACTIVE);

        AppUser developer = mockTargetUser(
                Role.DEVELOPER);

        ProjectMember existing = new ProjectMember();

        ReflectionTestUtils.setField(
                existing,
                "id",
                7L);

        ReflectionTestUtils.setField(
                existing,
                "joinedAt",
                OffsetDateTime.parse(
                        "2026-11-01T10:00:00Z"));

        existing.setProject(project);
        existing.setUser(developer);
        existing.setMemberRole(
                ProjectMemberRole.DEVELOPER);
        existing.setActive(false);

        when(
                projectMemberRepository
                        .findByProject_IdAndUser_Id(
                                PROJECT_ID,
                                TARGET_ID))
                .thenReturn(Optional.of(existing));

        when(projectMemberRepository.save(existing))
                .thenReturn(existing);

        ProjectMemberResponse response = projectMemberService.addMember(
                PROJECT_ID,
                request(ProjectMemberRole.DEVELOPER),
                ACTOR_ID);

        assertEquals(7L, response.membershipId());
        assertEquals(TARGET_ID, response.userId());

        assertEquals(
                ProjectMemberRole.DEVELOPER,
                response.memberRole());

        assertTrue(response.active());
        assertTrue(existing.isActive());

        verify(projectMemberRepository).save(existing);
    }
}
