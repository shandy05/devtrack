
package com.devtrack.service;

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

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectMemberListingServiceTest {

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private ProjectMemberRepository projectMemberRepository;

    @Mock
    private UserRepository userRepository;

    private ProjectMemberService projectMemberService;

    private static final Long PROJECT_ID = 1L;
    private static final Long ACTOR_ID = 2L;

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

    private AppUser createUser(Long id, Role role) {

        AppUser user = new AppUser();

        ReflectionTestUtils.setField(user, "id", id);

        user.setFullName("Test User " + id);
        user.setEmail("user" + id + "@example.com");
        user.setRole(role);
        user.setEnabled(true);

        return user;
    }

    private AppUser mockActor(Role role) {

        AppUser actor = createUser(ACTOR_ID, role);

        when(userRepository.findById(ACTOR_ID))
                .thenReturn(Optional.of(actor));

        return actor;
    }

    private Project mockProject(Long creatorId) {

        Project project = new Project();

        ReflectionTestUtils.setField(
                project,
                "id",
                PROJECT_ID);

        project.setProjectKey("DVT");
        project.setName("DevTrack Platform");
        project.setStatus(ProjectStatus.ACTIVE);

        project.setCreatedBy(
                createUser(
                        creatorId,
                        Role.PROJECT_MANAGER));

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(Optional.of(project));

        return project;
    }

    private ProjectMember createMembership(
            Long membershipId,
            AppUser user,
            ProjectMemberRole role) {

        ProjectMember member = new ProjectMember();

        ReflectionTestUtils.setField(
                member,
                "id",
                membershipId);

        ReflectionTestUtils.setField(
                member,
                "joinedAt",
                OffsetDateTime.parse(
                        "2026-12-01T16:00:00Z"));

        member.setUser(user);
        member.setMemberRole(role);
        member.setActive(true);

        return member;
    }

    // ==========================================
    // 1. ADMINISTRATOR ACCESS
    // ==========================================

    @Test
    void administratorCanListProjectMembers() {

        mockActor(Role.ADMIN);
        mockProject(99L);

        AppUser developer = createUser(
                3L,
                Role.DEVELOPER);

        when(
                projectMemberRepository
                        .findByProject_IdAndActiveTrue(PROJECT_ID))
                .thenReturn(
                        List.of(
                                createMembership(
                                        10L,
                                        developer,
                                        ProjectMemberRole.DEVELOPER)));

        List<ProjectMemberResponse> result = projectMemberService.getProjectMembers(
                PROJECT_ID,
                ACTOR_ID);

        assertEquals(1, result.size());
        assertEquals(10L, result.get(0).membershipId());
        assertEquals(3L, result.get(0).userId());
        assertEquals("DVT", result.get(0).projectKey());
        assertEquals(
                ProjectMemberRole.DEVELOPER,
                result.get(0).memberRole());
        assertTrue(result.get(0).active());
        assertNotNull(result.get(0).joinedAt());

        verify(projectMemberRepository, never())
                .existsByProject_IdAndUser_IdAndActiveTrue(
                        anyLong(),
                        anyLong());
    }

    // ==========================================
    // 2. PROJECT CREATOR ACCESS
    // ==========================================

    @Test
    void projectCreatorCanListMembers() {

        mockActor(Role.PROJECT_MANAGER);
        mockProject(ACTOR_ID);

        when(
                projectMemberRepository
                        .findByProject_IdAndActiveTrue(PROJECT_ID))
                .thenReturn(List.of());

        List<ProjectMemberResponse> result = projectMemberService.getProjectMembers(
                PROJECT_ID,
                ACTOR_ID);

        assertTrue(result.isEmpty());

        verify(projectMemberRepository, never())
                .existsByProject_IdAndUser_IdAndActiveTrue(
                        anyLong(),
                        anyLong());
    }

    // ==========================================
    // 3. ACTIVE DEVELOPER ACCESS
    // ==========================================

    @Test
    void activeDeveloperCanListMembers() {

        mockActor(Role.DEVELOPER);
        mockProject(99L);

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                ACTOR_ID))
                .thenReturn(true);

        when(
                projectMemberRepository
                        .findByProject_IdAndActiveTrue(PROJECT_ID))
                .thenReturn(List.of());

        List<ProjectMemberResponse> result = projectMemberService.getProjectMembers(
                PROJECT_ID,
                ACTOR_ID);

        assertNotNull(result);

        verify(projectMemberRepository)
                .findByProject_IdAndActiveTrue(PROJECT_ID);
    }

    // ==========================================
    // 4. ACTIVE TESTER ACCESS
    // ==========================================

    @Test
    void activeTesterCanListMembers() {

        mockActor(Role.TESTER);
        mockProject(99L);

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                ACTOR_ID))
                .thenReturn(true);

        when(
                projectMemberRepository
                        .findByProject_IdAndActiveTrue(PROJECT_ID))
                .thenReturn(List.of());

        List<ProjectMemberResponse> result = projectMemberService.getProjectMembers(
                PROJECT_ID,
                ACTOR_ID);

        assertTrue(result.isEmpty());

        verify(projectMemberRepository)
                .findByProject_IdAndActiveTrue(PROJECT_ID);
    }

    // ==========================================
    // 5. NON-MEMBER ACCESS
    // ==========================================

    @Test
    void nonMemberCannotViewProjectTeam() {

        mockActor(Role.DEVELOPER);
        mockProject(99L);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService
                        .getProjectMembers(
                                PROJECT_ID,
                                ACTOR_ID));

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verify(projectMemberRepository, never())
                .findByProject_IdAndActiveTrue(PROJECT_ID);
    }

    // ==========================================
    // 6. INACTIVE MEMBERSHIP
    // ==========================================

    @Test
    void inactiveMembershipDoesNotGrantAccess() {

        mockActor(Role.TESTER);
        mockProject(99L);

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                ACTOR_ID))
                .thenReturn(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService
                        .getProjectMembers(
                                PROJECT_ID,
                                ACTOR_ID));

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode());
    }

    // ==========================================
    // 7. DISABLED USER
    // ==========================================

    @Test
    void disabledUserCannotListProjectMembers() {

        AppUser actor = mockActor(Role.DEVELOPER);
        actor.setEnabled(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService
                        .getProjectMembers(
                                PROJECT_ID,
                                ACTOR_ID));

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    // ==========================================
    // 8. UNAUTHENTICATED USER
    // ==========================================

    @Test
    void unauthenticatedUserCannotListMembers() {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService
                        .getProjectMembers(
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

    // ==========================================
    // 9. NONEXISTENT USER
    // ==========================================

    @Test
    void nonexistentUserCannotListMembers() {

        when(userRepository.findById(ACTOR_ID))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService
                        .getProjectMembers(
                                PROJECT_ID,
                                ACTOR_ID));

        assertEquals(
                HttpStatus.UNAUTHORIZED,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    // ==========================================
    // 10. INVALID PROJECT ID
    // ==========================================

    @Test
    void invalidProjectIdReturns404() {

        mockActor(Role.ADMIN);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService
                        .getProjectMembers(
                                -1L,
                                ACTOR_ID));

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    // ==========================================
    // 11. MISSING PROJECT
    // ==========================================

    @Test
    void missingProjectReturns404() {

        mockActor(Role.ADMIN);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectMemberService
                        .getProjectMembers(
                                PROJECT_ID,
                                ACTOR_ID));

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode());

        verifyNoInteractions(projectMemberRepository);
    }

    // ==========================================
    // 12. EMPTY PROJECT TEAM
    // ==========================================

    @Test
    void authorizedUserCanReceiveEmptyMemberList() {

        mockActor(Role.ADMIN);
        mockProject(99L);

        when(
                projectMemberRepository
                        .findByProject_IdAndActiveTrue(PROJECT_ID))
                .thenReturn(List.of());

        List<ProjectMemberResponse> result = projectMemberService.getProjectMembers(
                PROJECT_ID,
                ACTOR_ID);

        assertNotNull(result);
        assertTrue(result.isEmpty());
    }
}
