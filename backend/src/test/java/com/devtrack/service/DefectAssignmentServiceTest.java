
package com.devtrack.service;

import com.devtrack.dto.defect.AssignDefectRequest;
import com.devtrack.dto.defect.DefectResponse;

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

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DefectAssignmentServiceTest {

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
    private static final Long ASSIGNEE_ID = 20L;
    private static final Long REPORTER_ID = 30L;

    // ==========================================
    // TEST HELPERS
    // ==========================================

    private AppUser newUser(Long id, Role role) {

        AppUser user = new AppUser();

        ReflectionTestUtils.setField(user, "id", id);

        user.setFullName("Test User " + id);
        user.setEmail("user" + id + "@example.com");
        user.setRole(role);
        user.setEnabled(true);

        return user;
    }

    private AppUser mockActor(Role role) {

        AppUser actor = newUser(ACTOR_ID, role);

        when(userRepository.findById(ACTOR_ID))
                .thenReturn(Optional.of(actor));

        return actor;
    }

    private Project mockProject(ProjectStatus status) {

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

    private void allowProjectManager() {

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                                PROJECT_ID,
                                ACTOR_ID,
                                ProjectMemberRole.PROJECT_MANAGER))
                .thenReturn(true);
    }

    private Project setupManager(ProjectStatus status) {

        mockActor(Role.PROJECT_MANAGER);

        Project project = mockProject(status);

        allowProjectManager();

        return project;
    }

    private Defect mockDefect(
            Project project,
            DefectStatus status,
            long version) {

        Defect defect = new Defect();

        ReflectionTestUtils.setField(
                defect,
                "id",
                DEFECT_ID);

        ReflectionTestUtils.setField(
                defect,
                "version",
                version);

        defect.setProject(project);
        defect.setReportedBy(
                newUser(REPORTER_ID, Role.TESTER));

        defect.setTitle("Login button not responding");

        defect.setDescription(
                "Login form cannot be submitted");

        defect.setStatus(status);

        when(defectRepository.findById(DEFECT_ID))
                .thenReturn(Optional.of(defect));

        return defect;
    }

    private AppUser mockEligibleDeveloper() {

        AppUser developer = newUser(
                ASSIGNEE_ID,
                Role.DEVELOPER);

        when(userRepository.findById(ASSIGNEE_ID))
                .thenReturn(Optional.of(developer));

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                                PROJECT_ID,
                                ASSIGNEE_ID,
                                ProjectMemberRole.DEVELOPER))
                .thenReturn(true);

        return developer;
    }

    private void mockSuccessfulSave(long nextVersion) {

        when(
                defectRepository.saveAndFlush(
                        any(Defect.class)))
                .thenAnswer(invocation -> {

                    Defect defect = invocation.getArgument(0);

                    ReflectionTestUtils.setField(
                            defect,
                            "version",
                            nextVersion);

                    return defect;
                });
    }

    private AssignDefectRequest validRequest() {

        return new AssignDefectRequest(
                ASSIGNEE_ID,
                0L);
    }

    private void assertStatus(
            HttpStatus expected,
            Long projectId,
            Long defectId,
            AssignDefectRequest request,
            Long actorId) {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> defectService.assignDefect(
                        projectId,
                        defectId,
                        request,
                        actorId));

        assertEquals(
                expected,
                exception.getStatusCode());

        verify(defectRepository, never())
                .saveAndFlush(any(Defect.class));
    }

    private void assertDefaultStatus(HttpStatus expected) {

        assertStatus(
                expected,
                PROJECT_ID,
                DEFECT_ID,
                validRequest(),
                ACTOR_ID);
    }

    // ==========================================
    // 1. MANAGER ASSIGNS A NEW DEFECT
    // ==========================================

    @Test
    void managerCanAssignNewDefect() {

        Project project = setupManager(
                ProjectStatus.ACTIVE);

        Defect defect = mockDefect(
                project,
                DefectStatus.NEW,
                0L);

        mockEligibleDeveloper();
        mockSuccessfulSave(1L);

        DefectResponse response = defectService.assignDefect(
                PROJECT_ID,
                DEFECT_ID,
                validRequest(),
                ACTOR_ID);

        assertEquals(DEFECT_ID, response.id());
        assertEquals(PROJECT_ID, response.projectId());
        assertEquals(ASSIGNEE_ID, response.assignedToId());

        assertEquals(
                "Test User 20",
                response.assignedToName());

        assertEquals(
                DefectStatus.ASSIGNED,
                response.status());

        assertEquals(1L, response.version());

        verify(defectRepository)
                .saveAndFlush(same(defect));
    }

    // ==========================================
    // 2. ADMINISTRATOR ASSIGNMENT
    // ==========================================

    @Test
    void administratorCanAssignWithoutManagerMembership() {

        mockActor(Role.ADMIN);

        Project project = mockProject(
                ProjectStatus.ACTIVE);

        mockDefect(
                project,
                DefectStatus.NEW,
                0L);

        mockEligibleDeveloper();
        mockSuccessfulSave(1L);

        DefectResponse response = defectService.assignDefect(
                PROJECT_ID,
                DEFECT_ID,
                validRequest(),
                ACTOR_ID);

        assertEquals(ASSIGNEE_ID, response.assignedToId());
        assertEquals(DefectStatus.ASSIGNED, response.status());

        verify(projectMemberRepository, never())
                .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                        PROJECT_ID,
                        ACTOR_ID,
                        ProjectMemberRole.PROJECT_MANAGER);
    }

    // ==========================================
    // 3. REASSIGN TO DIFFERENT DEVELOPER
    // ==========================================

    @Test
    void assignedDefectCanBeReassigned() {

        Project project = setupManager(
                ProjectStatus.ACTIVE);

        Defect defect = mockDefect(
                project,
                DefectStatus.ASSIGNED,
                4L);

        defect.setAssignedTo(
                newUser(99L, Role.DEVELOPER));

        mockEligibleDeveloper();
        mockSuccessfulSave(5L);

        DefectResponse response = defectService.assignDefect(
                PROJECT_ID,
                DEFECT_ID,
                new AssignDefectRequest(
                        ASSIGNEE_ID,
                        4L),
                ACTOR_ID);

        assertEquals(ASSIGNEE_ID, response.assignedToId());
        assertEquals(DefectStatus.ASSIGNED, response.status());
        assertEquals(5L, response.version());
    }

    // ==========================================
    // 4. TRIAGED DEFECT CAN BE ASSIGNED
    // ==========================================

    @Test
    void triagedDefectCanBeAssigned() {

        Project project = setupManager(
                ProjectStatus.ACTIVE);

        mockDefect(project, DefectStatus.TRIAGED, 0L);

        mockEligibleDeveloper();
        mockSuccessfulSave(1L);

        DefectResponse response = defectService.assignDefect(
                PROJECT_ID,
                DEFECT_ID,
                validRequest(),
                ACTOR_ID);

        assertEquals(DefectStatus.ASSIGNED, response.status());
    }

    // ==========================================
    // 5. REOPENED DEFECT CAN BE ASSIGNED
    // ==========================================

    @Test
    void reopenedDefectCanBeAssigned() {

        Project project = setupManager(
                ProjectStatus.ACTIVE);

        mockDefect(project, DefectStatus.REOPENED, 0L);

        mockEligibleDeveloper();
        mockSuccessfulSave(1L);

        DefectResponse response = defectService.assignDefect(
                PROJECT_ID,
                DEFECT_ID,
                validRequest(),
                ACTOR_ID);

        assertEquals(DefectStatus.ASSIGNED, response.status());
    }

    // ==========================================
    // 6. MISSING AUTHENTICATED USER
    // ==========================================

    @Test
    void nullAuthenticatedUserReturns401() {

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                PROJECT_ID,
                DEFECT_ID,
                validRequest(),
                null);

        verifyNoInteractions(
                userRepository,
                projectRepository,
                projectMemberRepository);
    }

    // ==========================================
    // 7. UNKNOWN AUTHENTICATED USER
    // ==========================================

    @Test
    void unknownAuthenticatedUserReturns401() {

        when(userRepository.findById(ACTOR_ID))
                .thenReturn(Optional.empty());

        assertDefaultStatus(HttpStatus.UNAUTHORIZED);

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    // ==========================================
    // 8. DISABLED AUTHENTICATED USER
    // ==========================================

    @Test
    void disabledActorReturns401() {

        AppUser actor = mockActor(
                Role.PROJECT_MANAGER);

        actor.setEnabled(false);

        assertDefaultStatus(HttpStatus.UNAUTHORIZED);

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    // ==========================================
    // 9. DEVELOPER CANNOT ASSIGN
    // ==========================================

    @Test
    void developerCannotAssignDefects() {

        mockActor(Role.DEVELOPER);
        mockProject(ProjectStatus.ACTIVE);

        assertDefaultStatus(HttpStatus.FORBIDDEN);

        verifyNoInteractions(projectMemberRepository);
    }

    // ==========================================
    // 10. MANAGER WITHOUT PROJECT PRIVILEGES
    // ==========================================

    @Test
    void managerWithoutActiveProjectRoleReturns403() {

        mockActor(Role.PROJECT_MANAGER);
        mockProject(ProjectStatus.ACTIVE);

        // No active manager membership is granted.

        assertDefaultStatus(HttpStatus.FORBIDDEN);

        verify(projectMemberRepository)
                .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                        PROJECT_ID,
                        ACTOR_ID,
                        ProjectMemberRole.PROJECT_MANAGER);
    }

    // ==========================================
    // 11. ARCHIVED PROJECT
    // ==========================================

    @Test
    void archivedProjectReturns409() {

        setupManager(ProjectStatus.ARCHIVED);

        assertDefaultStatus(HttpStatus.CONFLICT);

        verifyNoInteractions(defectRepository);
    }

    // ==========================================
    // 12. NULL ASSIGNMENT REQUEST
    // ==========================================

    @Test
    void nullAssignmentRequestReturns400() {

        setupManager(ProjectStatus.ACTIVE);

        assertStatus(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                DEFECT_ID,
                null,
                ACTOR_ID);
    }

    // ==========================================
    // 13. INVALID ASSIGNEE ID
    // ==========================================

    @Test
    void invalidAssigneeIdReturns400() {

        setupManager(ProjectStatus.ACTIVE);

        assertStatus(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                DEFECT_ID,
                new AssignDefectRequest(-1L, 0L),
                ACTOR_ID);
    }

    // ==========================================
    // 14. MISSING EXPECTED VERSION
    // ==========================================

    @Test
    void missingExpectedVersionReturns400() {

        setupManager(ProjectStatus.ACTIVE);

        assertStatus(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                DEFECT_ID,
                new AssignDefectRequest(
                        ASSIGNEE_ID,
                        null),
                ACTOR_ID);
    }

    // ==========================================
    // 15. NEGATIVE EXPECTED VERSION
    // ==========================================

    @Test
    void negativeExpectedVersionReturns400() {

        setupManager(ProjectStatus.ACTIVE);

        assertStatus(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                DEFECT_ID,
                new AssignDefectRequest(
                        ASSIGNEE_ID,
                        -1L),
                ACTOR_ID);
    }

    // ==========================================
    // 16. INVALID DEFECT ID
    // ==========================================

    @Test
    void invalidDefectIdReturns404() {

        setupManager(ProjectStatus.ACTIVE);

        assertStatus(
                HttpStatus.NOT_FOUND,
                PROJECT_ID,
                -1L,
                validRequest(),
                ACTOR_ID);
    }

    // ==========================================
    // 17. DEFECT DOES NOT EXIST
    // ==========================================

    @Test
    void missingDefectReturns404() {

        setupManager(ProjectStatus.ACTIVE);

        when(defectRepository.findById(DEFECT_ID))
                .thenReturn(Optional.empty());

        assertDefaultStatus(HttpStatus.NOT_FOUND);
    }

    // ==========================================
    // 18. DEFECT BELONGS TO OTHER PROJECT
    // ==========================================

    @Test
    void defectFromDifferentProjectReturns404() {

        setupManager(ProjectStatus.ACTIVE);

        Project otherProject = new Project();

        ReflectionTestUtils.setField(
                otherProject,
                "id",
                999L);

        mockDefect(
                otherProject,
                DefectStatus.NEW,
                0L);

        assertDefaultStatus(HttpStatus.NOT_FOUND);
    }

    // ==========================================
    // 19. STALE EXPECTED VERSION
    // ==========================================

    @Test
    void staleVersionReturns409() {

        Project project = setupManager(
                ProjectStatus.ACTIVE);

        mockDefect(
                project,
                DefectStatus.NEW,
                3L);

        assertDefaultStatus(HttpStatus.CONFLICT);

        verify(userRepository, never())
                .findById(ASSIGNEE_ID);
    }

    // ==========================================
    // 20. RESOLVED DEFECT CANNOT BE ASSIGNED
    // ==========================================

    @Test
    void resolvedDefectReturns409() {

        Project project = setupManager(
                ProjectStatus.ACTIVE);

        mockDefect(
                project,
                DefectStatus.RESOLVED,
                0L);

        assertDefaultStatus(HttpStatus.CONFLICT);
    }

    // ==========================================
    // 21. CLOSED DEFECT CANNOT BE ASSIGNED
    // ==========================================

    @Test
    void closedDefectReturns409() {

        Project project = setupManager(
                ProjectStatus.ACTIVE);

        mockDefect(
                project,
                DefectStatus.CLOSED,
                0L);

        assertDefaultStatus(HttpStatus.CONFLICT);
    }

    // ==========================================
    // 22. ASSIGNEE DOES NOT EXIST
    // ==========================================

    @Test
    void missingAssigneeReturns400() {

        Project project = setupManager(
                ProjectStatus.ACTIVE);

        mockDefect(
                project,
                DefectStatus.NEW,
                0L);

        when(userRepository.findById(ASSIGNEE_ID))
                .thenReturn(Optional.empty());

        assertDefaultStatus(HttpStatus.BAD_REQUEST);
    }

    // ==========================================
    // 23. ASSIGNEE IS DISABLED
    // ==========================================

    @Test
    void disabledAssigneeReturns400() {

        Project project = setupManager(
                ProjectStatus.ACTIVE);

        mockDefect(
                project,
                DefectStatus.NEW,
                0L);

        AppUser assignee = newUser(
                ASSIGNEE_ID,
                Role.DEVELOPER);

        assignee.setEnabled(false);

        when(userRepository.findById(ASSIGNEE_ID))
                .thenReturn(Optional.of(assignee));

        assertDefaultStatus(HttpStatus.BAD_REQUEST);
    }

    // ==========================================
    // 24. ASSIGNEE IS NOT A DEVELOPER
    // ==========================================

    @Test
    void nonDeveloperAssigneeReturns400() {

        Project project = setupManager(
                ProjectStatus.ACTIVE);

        mockDefect(
                project,
                DefectStatus.NEW,
                0L);

        AppUser assignee = newUser(
                ASSIGNEE_ID,
                Role.TESTER);

        when(userRepository.findById(ASSIGNEE_ID))
                .thenReturn(Optional.of(assignee));

        assertDefaultStatus(HttpStatus.BAD_REQUEST);
    }

    // ==========================================
    // 25. ASSIGNEE HAS NO ACTIVE MEMBERSHIP
    // ==========================================

    @Test
    void inactiveDeveloperMembershipReturns400() {

        Project project = setupManager(
                ProjectStatus.ACTIVE);

        mockDefect(
                project,
                DefectStatus.NEW,
                0L);

        AppUser assignee = newUser(
                ASSIGNEE_ID,
                Role.DEVELOPER);

        when(userRepository.findById(ASSIGNEE_ID))
                .thenReturn(Optional.of(assignee));

        // Membership lookup returns false.

        assertDefaultStatus(HttpStatus.BAD_REQUEST);

        verify(projectMemberRepository)
                .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                        PROJECT_ID,
                        ASSIGNEE_ID,
                        ProjectMemberRole.DEVELOPER);
    }

    // ==========================================
    // 26. DUPLICATE ASSIGNMENT
    // ==========================================

    @Test
    void duplicateAssignmentReturns409() {

        Project project = setupManager(
                ProjectStatus.ACTIVE);

        Defect defect = mockDefect(
                project,
                DefectStatus.ASSIGNED,
                0L);

        AppUser assignee = mockEligibleDeveloper();

        defect.setAssignedTo(assignee);

        assertDefaultStatus(HttpStatus.CONFLICT);

        assertEquals(
                ASSIGNEE_ID,
                defect.getAssignedTo().getId());

        verify(defectRepository, never())
                .saveAndFlush(any(Defect.class));
    }

    // ==========================================
    // 27. OPTIMISTIC LOCK FAILURE
    // ==========================================

    @Test
    void optimisticLockFailureReturns409() {

        Project project = setupManager(
                ProjectStatus.ACTIVE);

        mockDefect(
                project,
                DefectStatus.NEW,
                0L);

        mockEligibleDeveloper();

        when(
                defectRepository.saveAndFlush(
                        any(Defect.class)))
                .thenThrow(
                        new OptimisticLockingFailureException(
                                "Concurrent update"));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> defectService.assignDefect(
                        PROJECT_ID,
                        DEFECT_ID,
                        validRequest(),
                        ACTOR_ID));

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode());

        verify(defectRepository)
                .saveAndFlush(any(Defect.class));
    }
}
