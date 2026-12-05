
package com.devtrack.service;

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

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectMemberDeactivationServiceTest {

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private ProjectMemberRepository projectMemberRepository;

    @Mock
    private UserRepository userRepository;

    private ProjectMemberService projectMemberService;

    private static final Long PROJECT_ID = 1L;
    private static final Long MEMBER_ID = 2L;
    private static final Long ACTOR_ID = 10L;
    private static final Long TARGET_ID = 20L;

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

    private Project mockProject(
            ProjectStatus status,
            Long creatorId) {

        Project project = new Project();

        ReflectionTestUtils.setField(
                project,
                "id",
                PROJECT_ID);

        project.setProjectKey("DVT");
        project.setName("DevTrack Platform");
        project.setStatus(status);

        project.setCreatedBy(
                createUser(
                        creatorId,
                        Role.PROJECT_MANAGER));

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(Optional.of(project));

        return project;
    }

    private void allowManagerAccess() {

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                                PROJECT_ID,
                                ACTOR_ID,
                                ProjectMemberRole.PROJECT_MANAGER))
                .thenReturn(true);
    }

    private ProjectMember mockMembership(
            Project project,
            Long targetId,
            ProjectMemberRole memberRole,
            boolean active) {

        ProjectMember membership = new ProjectMember();

        ReflectionTestUtils.setField(
                membership,
                "id",
                MEMBER_ID);

        membership.setProject(project);

        membership.setUser(
                createUser(targetId, Role.DEVELOPER));

        membership.setMemberRole(memberRole);
        membership.setActive(active);

        when(projectMemberRepository.findById(MEMBER_ID))
                .thenReturn(Optional.of(membership));

        return membership;
    }

    private void assertStatus(
            HttpStatus expected,
            Long projectId,
            Long membershipId,
            Long actorId) {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService
                        .deactivateMember(
                                projectId,
                                membershipId,
                                actorId));

        assertEquals(
                expected,
                exception.getStatusCode());
    }

    // ==========================================
    // SUCCESSFUL DEACTIVATION
    // ==========================================

    @Test
    void projectManagerCanDeactivateDeveloper() {

        mockActor(Role.PROJECT_MANAGER);

        Project project = mockProject(
                ProjectStatus.ACTIVE,
                ACTOR_ID);

        allowManagerAccess();

        ProjectMember membership = mockMembership(
                project,
                TARGET_ID,
                ProjectMemberRole.DEVELOPER,
                true);

        projectMemberService.deactivateMember(
                PROJECT_ID,
                MEMBER_ID,
                ACTOR_ID);

        assertFalse(membership.isActive());

        verify(projectMemberRepository)
                .save(same(membership));

        verify(projectMemberRepository, never())
                .delete(any(ProjectMember.class));
    }

    @Test
    void administratorCanDeactivateTester() {

        mockActor(Role.ADMIN);

        Project project = mockProject(
                ProjectStatus.ACTIVE,
                ACTOR_ID);

        ProjectMember membership = mockMembership(
                project,
                TARGET_ID,
                ProjectMemberRole.TESTER,
                true);

        projectMemberService.deactivateMember(
                PROJECT_ID,
                MEMBER_ID,
                ACTOR_ID);

        assertFalse(membership.isActive());

        verify(projectMemberRepository)
                .save(same(membership));
    }

    @Test
    void administratorCanDeactivateOtherProjectManager() {

        mockActor(Role.ADMIN);

        Project project = mockProject(
                ProjectStatus.ACTIVE,
                ACTOR_ID);

        ProjectMember membership = mockMembership(
                project,
                TARGET_ID,
                ProjectMemberRole.PROJECT_MANAGER,
                true);

        projectMemberService.deactivateMember(
                PROJECT_ID,
                MEMBER_ID,
                ACTOR_ID);

        assertFalse(membership.isActive());

        verify(projectMemberRepository)
                .save(same(membership));
    }

    // ==========================================
    // AUTHENTICATION
    // ==========================================

    @Test
    void unauthenticatedUserCannotDeactivateMember() {

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                PROJECT_ID,
                MEMBER_ID,
                null);

        verifyNoInteractions(
                userRepository,
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void nonexistentActorCannotDeactivateMember() {

        when(userRepository.findById(ACTOR_ID))
                .thenReturn(Optional.empty());

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                PROJECT_ID,
                MEMBER_ID,
                ACTOR_ID);

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void disabledActorCannotDeactivateMember() {

        AppUser actor = mockActor(
                Role.PROJECT_MANAGER);

        actor.setEnabled(false);

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                PROJECT_ID,
                MEMBER_ID,
                ACTOR_ID);

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    // ==========================================
    // AUTHORIZATION
    // ==========================================

    @Test
    void developerCannotDeactivateMember() {

        mockActor(Role.DEVELOPER);

        mockProject(
                ProjectStatus.ACTIVE,
                ACTOR_ID);

        assertStatus(
                HttpStatus.FORBIDDEN,
                PROJECT_ID,
                MEMBER_ID,
                ACTOR_ID);

        verify(projectMemberRepository, never())
                .findById(anyLong());

        verify(projectMemberRepository, never())
                .save(any(ProjectMember.class));
    }

    @Test
    void managerWithoutProjectPermissionCannotDeactivate() {

        mockActor(Role.PROJECT_MANAGER);

        mockProject(
                ProjectStatus.ACTIVE,
                ACTOR_ID);

        // No active PROJECT_MANAGER membership is granted.

        assertStatus(
                HttpStatus.FORBIDDEN,
                PROJECT_ID,
                MEMBER_ID,
                ACTOR_ID);

        verify(projectMemberRepository, never())
                .save(any(ProjectMember.class));
    }

    @Test
    void managerCannotDeactivateAnotherProjectManager() {

        mockActor(Role.PROJECT_MANAGER);

        Project project = mockProject(
                ProjectStatus.ACTIVE,
                ACTOR_ID);

        allowManagerAccess();

        ProjectMember membership = mockMembership(
                project,
                TARGET_ID,
                ProjectMemberRole.PROJECT_MANAGER,
                true);

        assertStatus(
                HttpStatus.FORBIDDEN,
                PROJECT_ID,
                MEMBER_ID,
                ACTOR_ID);

        assertTrue(membership.isActive());

        verify(projectMemberRepository, never())
                .save(any(ProjectMember.class));
    }

    // ==========================================
    // PROJECT VALIDATION
    // ==========================================

    @Test
    void invalidProjectIdReturns404() {

        mockActor(Role.ADMIN);

        assertStatus(
                HttpStatus.NOT_FOUND,
                -1L,
                MEMBER_ID,
                ACTOR_ID);

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    @Test
    void missingProjectReturns404() {

        mockActor(Role.ADMIN);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(Optional.empty());

        assertStatus(
                HttpStatus.NOT_FOUND,
                PROJECT_ID,
                MEMBER_ID,
                ACTOR_ID);

        verifyNoInteractions(projectMemberRepository);
    }

    @Test
    void archivedProjectRejectsDeactivation() {

        mockActor(Role.ADMIN);

        mockProject(
                ProjectStatus.ARCHIVED,
                ACTOR_ID);

        assertStatus(
                HttpStatus.CONFLICT,
                PROJECT_ID,
                MEMBER_ID,
                ACTOR_ID);

        verify(projectMemberRepository, never())
                .findById(anyLong());

        verify(projectMemberRepository, never())
                .save(any(ProjectMember.class));
    }

    // ==========================================
    // MEMBERSHIP VALIDATION
    // ==========================================

    @Test
    void invalidMembershipIdReturns404() {

        mockActor(Role.ADMIN);

        mockProject(
                ProjectStatus.ACTIVE,
                ACTOR_ID);

        assertStatus(
                HttpStatus.NOT_FOUND,
                PROJECT_ID,
                -1L,
                ACTOR_ID);

        verify(projectMemberRepository, never())
                .findById(anyLong());
    }

    @Test
    void missingMembershipReturns404() {

        mockActor(Role.ADMIN);

        mockProject(
                ProjectStatus.ACTIVE,
                ACTOR_ID);

        when(projectMemberRepository.findById(MEMBER_ID))
                .thenReturn(Optional.empty());

        assertStatus(
                HttpStatus.NOT_FOUND,
                PROJECT_ID,
                MEMBER_ID,
                ACTOR_ID);

        verify(projectMemberRepository, never())
                .save(any(ProjectMember.class));
    }

    @Test
    void membershipFromDifferentProjectReturns404() {

        mockActor(Role.ADMIN);

        mockProject(
                ProjectStatus.ACTIVE,
                ACTOR_ID);

        Project otherProject = new Project();

        ReflectionTestUtils.setField(
                otherProject,
                "id",
                999L);

        ProjectMember membership = mockMembership(
                otherProject,
                TARGET_ID,
                ProjectMemberRole.DEVELOPER,
                true);

        assertStatus(
                HttpStatus.NOT_FOUND,
                PROJECT_ID,
                MEMBER_ID,
                ACTOR_ID);

        assertTrue(membership.isActive());

        verify(projectMemberRepository, never())
                .save(any(ProjectMember.class));
    }

    @Test
    void alreadyInactiveMembershipReturns409() {

        mockActor(Role.ADMIN);

        Project project = mockProject(
                ProjectStatus.ACTIVE,
                ACTOR_ID);

        ProjectMember membership = mockMembership(
                project,
                TARGET_ID,
                ProjectMemberRole.DEVELOPER,
                false);

        assertStatus(
                HttpStatus.CONFLICT,
                PROJECT_ID,
                MEMBER_ID,
                ACTOR_ID);

        assertFalse(membership.isActive());

        verify(projectMemberRepository, never())
                .save(any(ProjectMember.class));
    }

    // ==========================================
    // PROTECTED MEMBERSHIPS
    // ==========================================

    @Test
    void projectCreatorCannotBeDeactivated() {

        mockActor(Role.ADMIN);

        Project project = mockProject(
                ProjectStatus.ACTIVE,
                TARGET_ID);

        ProjectMember membership = mockMembership(
                project,
                TARGET_ID,
                ProjectMemberRole.PROJECT_MANAGER,
                true);

        assertStatus(
                HttpStatus.CONFLICT,
                PROJECT_ID,
                MEMBER_ID,
                ACTOR_ID);

        assertTrue(membership.isActive());

        verify(projectMemberRepository, never())
                .save(any(ProjectMember.class));
    }

    @Test
    void actorCannotDeactivateOwnMembership() {

        mockActor(Role.ADMIN);

        Project project = mockProject(
                ProjectStatus.ACTIVE,
                999L);

        ProjectMember membership = mockMembership(
                project,
                ACTOR_ID,
                ProjectMemberRole.DEVELOPER,
                true);

        assertStatus(
                HttpStatus.CONFLICT,
                PROJECT_ID,
                MEMBER_ID,
                ACTOR_ID);

        assertTrue(membership.isActive());

        verify(projectMemberRepository, never())
                .save(any(ProjectMember.class));
    }
}
