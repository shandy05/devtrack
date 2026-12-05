
package com.devtrack.service;

import com.devtrack.dto.defect.DefectResponse;
import com.devtrack.dto.defect.UpdateDefectStatusRequest;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Defect;
import com.devtrack.entity.Project;

import com.devtrack.enums.DefectStatus;
import com.devtrack.enums.ProjectMemberRole;
import com.devtrack.enums.ProjectStatus;
import com.devtrack.enums.Role;

import com.devtrack.repository.DefectRepository;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DefectStatusWorkflowServiceTest {

    @Mock
    private DefectRepository defectRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private ProjectMemberRepository projectMemberRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private DefectService defectService;

    private static final Long PROJECT_ID = 1L;
    private static final Long DEFECT_ID = 100L;
    private static final Long ACTOR_ID = 10L;
    private static final Long REPORTER_ID = 30L;

    // ==========================================
    // TEST HELPERS
    // ==========================================

    private AppUser user(Long id, Role role) {

        AppUser result = new AppUser();

        ReflectionTestUtils.setField(
                result, "id", id);

        result.setFullName("Test User " + id);
        result.setEmail("user" + id + "@example.com");
        result.setRole(role);
        result.setEnabled(true);

        return result;
    }

    private AppUser stubActor(Role role) {

        AppUser actor = user(ACTOR_ID, role);

        when(userRepository.findById(ACTOR_ID))
                .thenReturn(Optional.of(actor));

        return actor;
    }

    private Project stubProject(ProjectStatus status) {

        Project project = new Project();

        ReflectionTestUtils.setField(
                project, "id", PROJECT_ID);

        project.setProjectKey("DVT");
        project.setName("DevTrack Platform");
        project.setStatus(status);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(Optional.of(project));

        return project;
    }

    private void allowProjectAccess() {

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                ACTOR_ID))
                .thenReturn(true);
    }

    private Project accessibleProject(Role role) {

        stubActor(role);

        Project project = stubProject(
                ProjectStatus.ACTIVE);

        if (role != Role.ADMIN) {
            allowProjectAccess();
        }

        return project;
    }

    private Defect stubDefect(
            Project project,
            DefectStatus status,
            long version) {

        Defect defect = new Defect();

        ReflectionTestUtils.setField(
                defect, "id", DEFECT_ID);

        ReflectionTestUtils.setField(
                defect, "version", version);

        defect.setProject(project);
        defect.setReportedBy(
                user(REPORTER_ID, Role.TESTER));

        defect.setTitle("Login button not responding");

        defect.setDescription(
                "Login form cannot be submitted");

        defect.setStatus(status);

        when(defectRepository.findById(DEFECT_ID))
                .thenReturn(Optional.of(defect));

        return defect;
    }

    private Defect readyDefect(
            Role actorRole,
            DefectStatus status,
            long version) {

        Project project = accessibleProject(actorRole);

        return stubDefect(project, status, version);
    }

    private void allowManager() {

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                                PROJECT_ID,
                                ACTOR_ID,
                                ProjectMemberRole.PROJECT_MANAGER))
                .thenReturn(true);
    }

    private void allowTester() {

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                                PROJECT_ID,
                                ACTOR_ID,
                                ProjectMemberRole.TESTER))
                .thenReturn(true);
    }

    private void allowAssignedDeveloper(Defect defect) {

        defect.setAssignedTo(
                user(ACTOR_ID, Role.DEVELOPER));

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                                PROJECT_ID,
                                ACTOR_ID,
                                ProjectMemberRole.DEVELOPER))
                .thenReturn(true);
    }

    private void mockSuccessfulSave(long newVersion) {

        when(
                defectRepository.saveAndFlush(
                        any(Defect.class)))
                .thenAnswer(invocation -> {

                    Defect defect = invocation.getArgument(0);

                    ReflectionTestUtils.setField(
                            defect, "version", newVersion);

                    return defect;
                });
    }

    private DefectResponse transition(
            DefectStatus requested,
            long expectedVersion) {

        return defectService.updateDefectStatus(
                PROJECT_ID,
                DEFECT_ID,
                new UpdateDefectStatusRequest(
                        requested,
                        expectedVersion),
                ACTOR_ID);
    }

    private void assertRejected(
            HttpStatus expectedStatus,
            Long projectId,
            Long defectId,
            UpdateDefectStatusRequest request,
            Long actorId) {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> defectService.updateDefectStatus(
                        projectId,
                        defectId,
                        request,
                        actorId));

        assertEquals(
                expectedStatus,
                exception.getStatusCode());

        verify(defectRepository, never())
                .saveAndFlush(any(Defect.class));
    }

    private void assertRejected(
            HttpStatus expectedStatus,
            DefectStatus requested,
            long version) {

        assertRejected(
                expectedStatus,
                PROJECT_ID,
                DEFECT_ID,
                new UpdateDefectStatusRequest(
                        requested,
                        version),
                ACTOR_ID);
    }

    // ==========================================
    // VALID TRANSITIONS
    // ==========================================

    @Test
    void managerCanTriageNewDefect() {

        readyDefect(
                Role.PROJECT_MANAGER,
                DefectStatus.NEW,
                0L);

        allowManager();
        mockSuccessfulSave(1L);

        DefectResponse response = transition(DefectStatus.TRIAGED, 0L);

        assertEquals(
                DefectStatus.TRIAGED,
                response.status());

        assertEquals(1L, response.version());

        verify(defectRepository)
                .saveAndFlush(any(Defect.class));
    }

    @Test
    void administratorCanRejectNewDefect() {

        readyDefect(
                Role.ADMIN,
                DefectStatus.NEW,
                0L);

        mockSuccessfulSave(1L);

        DefectResponse response = transition(DefectStatus.REJECTED, 0L);

        assertEquals(
                DefectStatus.REJECTED,
                response.status());

        verifyNoInteractions(projectMemberRepository);
    }

    @Test
    void assignedDeveloperCanStartWork() {

        Defect defect = readyDefect(
                Role.DEVELOPER,
                DefectStatus.ASSIGNED,
                1L);

        allowAssignedDeveloper(defect);
        mockSuccessfulSave(2L);

        DefectResponse response = transition(DefectStatus.IN_PROGRESS, 1L);

        assertEquals(
                DefectStatus.IN_PROGRESS,
                response.status());

        assertEquals(ACTOR_ID, response.assignedToId());
        assertEquals(2L, response.version());
    }

    @Test
    void assignedDeveloperCanResolveDefect() {

        Defect defect = readyDefect(
                Role.DEVELOPER,
                DefectStatus.IN_PROGRESS,
                2L);

        allowAssignedDeveloper(defect);
        mockSuccessfulSave(3L);

        DefectResponse response = transition(DefectStatus.RESOLVED, 2L);

        assertEquals(
                DefectStatus.RESOLVED,
                response.status());

        assertNotNull(response.resolvedAt());
        assertNull(response.closedAt());
        assertEquals(3L, response.version());
    }

    @Test
    void testerCanVerifyResolvedDefect() {

        Defect defect = readyDefect(
                Role.TESTER,
                DefectStatus.RESOLVED,
                3L);

        OffsetDateTime resolvedAt = OffsetDateTime.parse(
                "2026-12-01T10:00:00Z");

        defect.setResolvedAt(resolvedAt);

        allowTester();
        mockSuccessfulSave(4L);

        DefectResponse response = transition(DefectStatus.VERIFIED, 3L);

        assertEquals(
                DefectStatus.VERIFIED,
                response.status());

        assertEquals(resolvedAt, response.resolvedAt());
        assertNull(response.closedAt());
    }

    @Test
    void testerCanReopenResolvedDefect() {

        Defect defect = readyDefect(
                Role.TESTER,
                DefectStatus.RESOLVED,
                3L);

        defect.setResolvedAt(
                OffsetDateTime.parse(
                        "2026-12-01T10:00:00Z"));

        allowTester();
        mockSuccessfulSave(4L);

        DefectResponse response = transition(DefectStatus.REOPENED, 3L);

        assertEquals(
                DefectStatus.REOPENED,
                response.status());

        assertNull(response.resolvedAt());
        assertNull(response.closedAt());
        assertEquals(4L, response.version());
    }

    @Test
    void managerCanCloseVerifiedDefect() {

        Defect defect = readyDefect(
                Role.PROJECT_MANAGER,
                DefectStatus.VERIFIED,
                4L);

        OffsetDateTime resolvedAt = OffsetDateTime.parse(
                "2026-12-01T10:00:00Z");

        defect.setResolvedAt(resolvedAt);

        allowManager();
        mockSuccessfulSave(5L);

        DefectResponse response = transition(DefectStatus.CLOSED, 4L);

        assertEquals(
                DefectStatus.CLOSED,
                response.status());

        assertEquals(resolvedAt, response.resolvedAt());
        assertNotNull(response.closedAt());
        assertEquals(5L, response.version());
    }

    @Test
    void managerCanReopenVerifiedDefect() {

        Defect defect = readyDefect(
                Role.PROJECT_MANAGER,
                DefectStatus.VERIFIED,
                4L);

        OffsetDateTime previous = OffsetDateTime.parse(
                "2026-12-01T10:00:00Z");

        defect.setResolvedAt(previous);
        defect.setClosedAt(previous);

        allowManager();
        mockSuccessfulSave(5L);

        DefectResponse response = transition(DefectStatus.REOPENED, 4L);

        assertEquals(
                DefectStatus.REOPENED,
                response.status());

        assertNull(response.resolvedAt());
        assertNull(response.closedAt());
    }

    @Test
    void assignedDeveloperCanRestartReopenedDefect() {

        Defect defect = readyDefect(
                Role.DEVELOPER,
                DefectStatus.REOPENED,
                5L);

        allowAssignedDeveloper(defect);
        mockSuccessfulSave(6L);

        DefectResponse response = transition(DefectStatus.IN_PROGRESS, 5L);

        assertEquals(
                DefectStatus.IN_PROGRESS,
                response.status());

        assertEquals(6L, response.version());
    }

    @Test
    void administratorCanVerifyWithoutProjectMembership() {

        readyDefect(
                Role.ADMIN,
                DefectStatus.RESOLVED,
                3L);

        mockSuccessfulSave(4L);

        DefectResponse response = transition(DefectStatus.VERIFIED, 3L);

        assertEquals(
                DefectStatus.VERIFIED,
                response.status());

        verifyNoInteractions(projectMemberRepository);
    }

    // ==========================================
    // AUTHENTICATION AND PROJECT ACCESS
    // ==========================================

    @Test
    void nullActorReturns401() {

        assertRejected(
                HttpStatus.UNAUTHORIZED,
                PROJECT_ID,
                DEFECT_ID,
                new UpdateDefectStatusRequest(
                        DefectStatus.IN_PROGRESS,
                        0L),
                null);

        verifyNoInteractions(userRepository);
    }

    @Test
    void missingActorReturns401() {

        when(userRepository.findById(ACTOR_ID))
                .thenReturn(Optional.empty());

        assertRejected(
                HttpStatus.UNAUTHORIZED,
                DefectStatus.IN_PROGRESS,
                0L);
    }

    @Test
    void disabledActorReturns401() {

        AppUser actor = stubActor(Role.DEVELOPER);
        actor.setEnabled(false);

        assertRejected(
                HttpStatus.UNAUTHORIZED,
                DefectStatus.IN_PROGRESS,
                0L);

        verifyNoInteractions(projectRepository);
    }

    @Test
    void missingProjectReturns404() {

        stubActor(Role.DEVELOPER);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(Optional.empty());

        assertRejected(
                HttpStatus.NOT_FOUND,
                DefectStatus.IN_PROGRESS,
                0L);
    }

    @Test
    void nonMemberCannotUpdateDefect() {

        stubActor(Role.DEVELOPER);
        stubProject(ProjectStatus.ACTIVE);

        // General project membership returns false.

        assertRejected(
                HttpStatus.NOT_FOUND,
                DefectStatus.IN_PROGRESS,
                0L);

        verifyNoInteractions(defectRepository);
    }

    @Test
    void archivedProjectCannotChangeDefectStatus() {

        stubActor(Role.PROJECT_MANAGER);
        stubProject(ProjectStatus.ARCHIVED);

        allowProjectAccess();

        assertRejected(
                HttpStatus.CONFLICT,
                DefectStatus.TRIAGED,
                0L);

        verifyNoInteractions(defectRepository);
    }

    // ==========================================
    // REQUEST VALIDATION
    // ==========================================

    @Test
    void nullRequestReturns400() {

        accessibleProject(Role.DEVELOPER);

        assertRejected(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                DEFECT_ID,
                null,
                ACTOR_ID);
    }

    @Test
    void missingStatusReturns400() {

        accessibleProject(Role.DEVELOPER);

        assertRejected(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                DEFECT_ID,
                new UpdateDefectStatusRequest(
                        null,
                        0L),
                ACTOR_ID);
    }

    @Test
    void missingVersionReturns400() {

        accessibleProject(Role.DEVELOPER);

        assertRejected(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                DEFECT_ID,
                new UpdateDefectStatusRequest(
                        DefectStatus.IN_PROGRESS,
                        null),
                ACTOR_ID);
    }

    @Test
    void negativeVersionReturns400() {

        accessibleProject(Role.DEVELOPER);

        assertRejected(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                DEFECT_ID,
                new UpdateDefectStatusRequest(
                        DefectStatus.IN_PROGRESS,
                        -1L),
                ACTOR_ID);
    }

    // ==========================================
    // DEFECT VALIDATION
    // ==========================================

    @Test
    void invalidDefectIdReturns404() {

        accessibleProject(Role.DEVELOPER);

        assertRejected(
                HttpStatus.NOT_FOUND,
                PROJECT_ID,
                -1L,
                new UpdateDefectStatusRequest(
                        DefectStatus.IN_PROGRESS,
                        0L),
                ACTOR_ID);
    }

    @Test
    void missingDefectReturns404() {

        accessibleProject(Role.DEVELOPER);

        when(defectRepository.findById(DEFECT_ID))
                .thenReturn(Optional.empty());

        assertRejected(
                HttpStatus.NOT_FOUND,
                DefectStatus.IN_PROGRESS,
                0L);
    }

    @Test
    void defectFromAnotherProjectReturns404() {

        Defect defect = readyDefect(
                Role.DEVELOPER,
                DefectStatus.ASSIGNED,
                0L);

        Project otherProject = new Project();

        ReflectionTestUtils.setField(
                otherProject, "id", 999L);

        defect.setProject(otherProject);

        assertRejected(
                HttpStatus.NOT_FOUND,
                DefectStatus.IN_PROGRESS,
                0L);
    }

    @Test
    void staleVersionReturns409() {

        readyDefect(
                Role.DEVELOPER,
                DefectStatus.ASSIGNED,
                3L);

        assertRejected(
                HttpStatus.CONFLICT,
                DefectStatus.IN_PROGRESS,
                2L);
    }

    // ==========================================
    // INVALID LIFECYCLE TRANSITIONS
    // ==========================================

    @Test
    void sameStatusTransitionReturns409() {

        readyDefect(
                Role.PROJECT_MANAGER,
                DefectStatus.NEW,
                0L);

        assertRejected(
                HttpStatus.CONFLICT,
                DefectStatus.NEW,
                0L);
    }

    @Test
    void directAssignedToClosedReturns409() {

        readyDefect(
                Role.DEVELOPER,
                DefectStatus.ASSIGNED,
                0L);

        assertRejected(
                HttpStatus.CONFLICT,
                DefectStatus.CLOSED,
                0L);
    }

    @Test
    void closedDefectCannotBeReopenedDirectly() {

        readyDefect(
                Role.PROJECT_MANAGER,
                DefectStatus.CLOSED,
                0L);

        assertRejected(
                HttpStatus.CONFLICT,
                DefectStatus.REOPENED,
                0L);
    }

    // ==========================================
    // ROLE-BASED AUTHORIZATION
    // ==========================================

    @Test
    void developerCannotTriageDefect() {

        readyDefect(
                Role.DEVELOPER,
                DefectStatus.NEW,
                0L);

        assertRejected(
                HttpStatus.FORBIDDEN,
                DefectStatus.TRIAGED,
                0L);
    }

    @Test
    void managerCannotPerformDeveloperTransition() {

        readyDefect(
                Role.PROJECT_MANAGER,
                DefectStatus.ASSIGNED,
                0L);

        assertRejected(
                HttpStatus.FORBIDDEN,
                DefectStatus.IN_PROGRESS,
                0L);
    }

    @Test
    void unassignedDeveloperCannotStartWork() {

        readyDefect(
                Role.DEVELOPER,
                DefectStatus.ASSIGNED,
                0L);

        assertRejected(
                HttpStatus.FORBIDDEN,
                DefectStatus.IN_PROGRESS,
                0L);
    }

    @Test
    void differentDeveloperCannotStartWork() {

        Defect defect = readyDefect(
                Role.DEVELOPER,
                DefectStatus.ASSIGNED,
                0L);

        defect.setAssignedTo(
                user(99L, Role.DEVELOPER));

        assertRejected(
                HttpStatus.FORBIDDEN,
                DefectStatus.IN_PROGRESS,
                0L);
    }

    @Test
    void assignedDeveloperNeedsActiveMembership() {

        Defect defect = readyDefect(
                Role.DEVELOPER,
                DefectStatus.ASSIGNED,
                0L);

        defect.setAssignedTo(
                user(ACTOR_ID, Role.DEVELOPER));

        // Role-specific membership returns false.

        assertRejected(
                HttpStatus.FORBIDDEN,
                DefectStatus.IN_PROGRESS,
                0L);

        verify(projectMemberRepository)
                .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                        PROJECT_ID,
                        ACTOR_ID,
                        ProjectMemberRole.DEVELOPER);
    }

    @Test
    void developerCannotVerifyDefect() {

        readyDefect(
                Role.DEVELOPER,
                DefectStatus.RESOLVED,
                0L);

        assertRejected(
                HttpStatus.FORBIDDEN,
                DefectStatus.VERIFIED,
                0L);
    }

    @Test
    void testerNeedsActiveReviewerMembership() {

        readyDefect(
                Role.TESTER,
                DefectStatus.RESOLVED,
                0L);

        // Role-specific TESTER membership returns false.

        assertRejected(
                HttpStatus.FORBIDDEN,
                DefectStatus.VERIFIED,
                0L);
    }

    @Test
    void managerNeedsActiveManagerMembership() {

        readyDefect(
                Role.PROJECT_MANAGER,
                DefectStatus.NEW,
                0L);

        // Role-specific manager membership returns false.

        assertRejected(
                HttpStatus.FORBIDDEN,
                DefectStatus.TRIAGED,
                0L);
    }

    // ==========================================
    // OPTIMISTIC LOCKING
    // ==========================================

    @Test
    void concurrentModificationReturns409() {

        Defect defect = readyDefect(
                Role.DEVELOPER,
                DefectStatus.ASSIGNED,
                0L);

        allowAssignedDeveloper(defect);

        when(
                defectRepository.saveAndFlush(
                        any(Defect.class)))
                .thenThrow(
                        new OptimisticLockingFailureException(
                                "Concurrent defect modification"));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> transition(
                        DefectStatus.IN_PROGRESS,
                        0L));

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode());

        verify(defectRepository)
                .saveAndFlush(any(Defect.class));
    }
}
