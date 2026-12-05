
package com.devtrack.integration;

import com.devtrack.dto.defect.AssignDefectRequest;
import com.devtrack.dto.defect.DefectCreateRequest;
import com.devtrack.dto.defect.DefectResponse;
import com.devtrack.dto.defect.UpdateDefectStatusRequest;
import com.devtrack.dto.project.ProjectCreateRequest;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Defect;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectMember;

import com.devtrack.enums.DefectPriority;
import com.devtrack.enums.DefectSeverity;
import com.devtrack.enums.DefectStatus;
import com.devtrack.enums.ProjectMemberRole;
import com.devtrack.enums.ProjectStatus;
import com.devtrack.enums.Role;

import com.devtrack.repository.DefectRepository;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;

import com.devtrack.service.DefectService;
import com.devtrack.service.ProjectService;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class DefectStatusWorkflowIntegrationTest {

    @Autowired
    private DefectService defectService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectMemberRepository projectMemberRepository;

    @Autowired
    private DefectRepository defectRepository;

    @Autowired
    private EntityManager entityManager;

    private AppUser manager;
    private AppUser developer;
    private AppUser tester;
    private AppUser outsider;

    private Long projectId;

    // ==========================================
    // DATABASE SETUP
    // ==========================================

    @BeforeEach
    void setUp() {

        manager = createUser(Role.PROJECT_MANAGER);

        developer = createUser(Role.DEVELOPER);

        tester = createUser(Role.TESTER);

        outsider = createUser(Role.DEVELOPER);

        Project project = createProject();

        projectId = project.getId();

        // ProjectService creates the initial
        // manager membership.

        addProjectMember(
                project,
                developer,
                ProjectMemberRole.DEVELOPER);

        addProjectMember(
                project,
                tester,
                ProjectMemberRole.TESTER);

        entityManager.flush();
        entityManager.clear();
    }

    // ==========================================
    // CREATE TEST USER
    // ==========================================

    private AppUser createUser(Role role) {

        String unique = UUID.randomUUID()
                .toString()
                .replace("-", "");

        AppUser user = new AppUser();

        user.setFullName(
                "Workflow " + role.name());

        user.setEmail(
                "workflow-" + unique + "@example.com");

        user.setPasswordHash(
                "unused-test-password-hash");

        user.setRole(role);
        user.setEnabled(true);

        return userRepository.saveAndFlush(user);
    }

    // ==========================================
    // CREATE TEST PROJECT
    // ==========================================

    private Project createProject() {

        String projectKey = "DT" + UUID.randomUUID()
                .toString()
                .substring(0, 6)
                .toUpperCase();

        ProjectCreateRequest request = new ProjectCreateRequest(
                projectKey,
                "Workflow Integration Project",
                "Database-backed status testing",
                null,
                null);

        projectService.createProject(
                request,
                manager.getId());

        return projectRepository.findAll()
                .stream()
                .filter(project -> projectKey.equals(
                        project.getProjectKey()))
                .findFirst()
                .orElseThrow();
    }

    // ==========================================
    // CREATE ACTIVE PROJECT MEMBER
    // ==========================================

    private void addProjectMember(
            Project project,
            AppUser user,
            ProjectMemberRole role) {

        ProjectMember member = new ProjectMember();

        member.setProject(project);
        member.setUser(user);
        member.setMemberRole(role);
        member.setActive(true);

        projectMemberRepository.saveAndFlush(member);
    }

    // ==========================================
    // CREATE NEW DEFECT
    // ==========================================

    private DefectResponse createDefect() {

        DefectCreateRequest request = new DefectCreateRequest(
                "Workflow integration defect",
                "Verify persistence of defect status changes",
                "Open the application and reproduce the issue",
                "Application should work",
                "Application does not work",
                "Integration test",
                DefectPriority.HIGH,
                DefectSeverity.MAJOR,
                null);

        return defectService.createDefect(
                projectId,
                request,
                developer.getId());
    }

    // ==========================================
    // ASSIGN DEFECT TO DEVELOPER
    // ==========================================

    private DefectResponse createAssignedDefect() {

        DefectResponse created = createDefect();

        return defectService.assignDefect(
                projectId,
                created.id(),
                new AssignDefectRequest(
                        developer.getId(),
                        created.version()),
                manager.getId());
    }

    // ==========================================
    // UPDATE DEFECT STATUS
    // ==========================================

    private DefectResponse updateStatus(
            DefectResponse previous,
            DefectStatus target,
            Long actorId) {

        return defectService.updateDefectStatus(
                projectId,
                previous.id(),
                new UpdateDefectStatusRequest(
                        target,
                        previous.version()),
                actorId);
    }

    // ==========================================
    // CREATE IN-PROGRESS DEFECT
    // ==========================================

    private DefectResponse createInProgressDefect() {

        DefectResponse assigned = createAssignedDefect();

        return updateStatus(
                assigned,
                DefectStatus.IN_PROGRESS,
                developer.getId());
    }

    // ==========================================
    // CREATE RESOLVED DEFECT
    // ==========================================

    private DefectResponse createResolvedDefect() {

        DefectResponse inProgress = createInProgressDefect();

        return updateStatus(
                inProgress,
                DefectStatus.RESOLVED,
                developer.getId());
    }

    // ==========================================
    // CREATE VERIFIED DEFECT
    // ==========================================

    private DefectResponse createVerifiedDefect() {

        DefectResponse resolved = createResolvedDefect();

        return updateStatus(
                resolved,
                DefectStatus.VERIFIED,
                tester.getId());
    }

    // ==========================================
    // RELOAD DEFECT FROM POSTGRESQL
    // ==========================================

    private Defect reloadDefect(Long defectId) {

        entityManager.flush();
        entityManager.clear();

        return defectRepository
                .findById(defectId)
                .orElseThrow();
    }

    // ==========================================
    // VERIFY REJECTED UPDATE
    // ==========================================

    private void assertUpdateRejected(
            HttpStatus expectedStatus,
            Long requestedProjectId,
            Long defectId,
            DefectStatus target,
            Long expectedVersion,
            Long actorId) {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> defectService.updateDefectStatus(
                        requestedProjectId,
                        defectId,
                        new UpdateDefectStatusRequest(
                                target,
                                expectedVersion),
                        actorId));

        assertEquals(
                expectedStatus,
                exception.getStatusCode());
    }

    // ==========================================
    // 1. MANAGER TRIAGES NEW DEFECT
    // ==========================================

    @Test
    void managerCanTriageNewDefect() {

        DefectResponse created = createDefect();

        DefectResponse updated = updateStatus(
                created,
                DefectStatus.TRIAGED,
                manager.getId());

        Defect stored = reloadDefect(updated.id());

        assertEquals(
                DefectStatus.TRIAGED,
                stored.getStatus());

        assertEquals(
                updated.version(),
                stored.getVersion());

        assertTrue(
                updated.version() > created.version());
    }

    // ==========================================
    // 2. MANAGER REJECTS NEW DEFECT
    // ==========================================

    @Test
    void managerCanRejectNewDefect() {

        DefectResponse created = createDefect();

        DefectResponse rejected = updateStatus(
                created,
                DefectStatus.REJECTED,
                manager.getId());

        Defect stored = reloadDefect(rejected.id());

        assertEquals(
                DefectStatus.REJECTED,
                stored.getStatus());

        assertNull(stored.getResolvedAt());
        assertNull(stored.getClosedAt());
    }

    // ==========================================
    // 3. DEVELOPER STARTS WORK
    // ==========================================

    @Test
    void assignedDeveloperCanStartWork() {

        DefectResponse assigned = createAssignedDefect();

        DefectResponse inProgress = updateStatus(
                assigned,
                DefectStatus.IN_PROGRESS,
                developer.getId());

        Defect stored = reloadDefect(
                inProgress.id());

        assertEquals(
                DefectStatus.IN_PROGRESS,
                stored.getStatus());

        assertEquals(
                developer.getId(),
                stored.getAssignedTo().getId());

        assertEquals(
                inProgress.version(),
                stored.getVersion());
    }

    // ==========================================
    // 4. RESOLUTION PERSISTS TIMESTAMP
    // ==========================================

    @Test
    void developerResolutionPersistsTimestamp() {

        DefectResponse inProgress = createInProgressDefect();

        DefectResponse resolved = updateStatus(
                inProgress,
                DefectStatus.RESOLVED,
                developer.getId());

        Defect stored = reloadDefect(
                resolved.id());

        assertEquals(
                DefectStatus.RESOLVED,
                stored.getStatus());

        assertNotNull(stored.getResolvedAt());
        assertNull(stored.getClosedAt());

        assertEquals(
                resolved.version(),
                stored.getVersion());
    }

    // ==========================================
    // 5. TESTER VERIFIES RESOLUTION
    // ==========================================

    @Test
    void testerCanVerifyResolvedDefect() {

        DefectResponse resolved = createResolvedDefect();

        DefectResponse verified = updateStatus(
                resolved,
                DefectStatus.VERIFIED,
                tester.getId());

        Defect stored = reloadDefect(
                verified.id());

        assertEquals(
                DefectStatus.VERIFIED,
                stored.getStatus());

        assertNotNull(stored.getResolvedAt());
        assertNull(stored.getClosedAt());
    }

    // ==========================================
    // 6. MANAGER CLOSES VERIFIED DEFECT
    // ==========================================

    @Test
    void managerCanCloseVerifiedDefect() {

        DefectResponse verified = createVerifiedDefect();

        DefectResponse closed = updateStatus(
                verified,
                DefectStatus.CLOSED,
                manager.getId());

        Defect stored = reloadDefect(closed.id());

        assertEquals(
                DefectStatus.CLOSED,
                stored.getStatus());

        assertNotNull(stored.getResolvedAt());
        assertNotNull(stored.getClosedAt());

        assertEquals(
                closed.version(),
                stored.getVersion());
    }

    // ==========================================
    // 7. REOPEN RESOLVED DEFECT
    // ==========================================

    @Test
    void reopeningResolvedDefectClearsTimestamps() {

        DefectResponse resolved = createResolvedDefect();

        assertNotNull(resolved.resolvedAt());

        DefectResponse reopened = updateStatus(
                resolved,
                DefectStatus.REOPENED,
                tester.getId());

        Defect stored = reloadDefect(reopened.id());

        assertEquals(
                DefectStatus.REOPENED,
                stored.getStatus());

        assertNull(stored.getResolvedAt());
        assertNull(stored.getClosedAt());
    }

    // ==========================================
    // 8. REOPEN VERIFIED DEFECT
    // ==========================================

    @Test
    void testerCanReopenVerifiedDefect() {

        DefectResponse verified = createVerifiedDefect();

        DefectResponse reopened = updateStatus(
                verified,
                DefectStatus.REOPENED,
                tester.getId());

        Defect stored = reloadDefect(reopened.id());

        assertEquals(
                DefectStatus.REOPENED,
                stored.getStatus());

        assertNull(stored.getResolvedAt());
        assertNull(stored.getClosedAt());
    }

    // ==========================================
    // 9. DEVELOPER RESTARTS REOPENED DEFECT
    // ==========================================

    @Test
    void developerCanRestartReopenedDefect() {

        DefectResponse resolved = createResolvedDefect();

        DefectResponse reopened = updateStatus(
                resolved,
                DefectStatus.REOPENED,
                tester.getId());

        DefectResponse restarted = updateStatus(
                reopened,
                DefectStatus.IN_PROGRESS,
                developer.getId());

        Defect stored = reloadDefect(
                restarted.id());

        assertEquals(
                DefectStatus.IN_PROGRESS,
                stored.getStatus());

        assertNull(stored.getResolvedAt());

        assertEquals(
                restarted.version(),
                stored.getVersion());
    }

    // ==========================================
    // 10. STALE VERSION DOES NOT MODIFY DEFECT
    // ==========================================

    @Test
    void staleVersionLeavesDatabaseUnchanged() {

        DefectResponse assigned = createAssignedDefect();

        DefectResponse inProgress = updateStatus(
                assigned,
                DefectStatus.IN_PROGRESS,
                developer.getId());

        assertUpdateRejected(
                HttpStatus.CONFLICT,
                projectId,
                inProgress.id(),
                DefectStatus.RESOLVED,
                assigned.version(),
                developer.getId());

        Defect stored = reloadDefect(
                inProgress.id());

        assertEquals(
                DefectStatus.IN_PROGRESS,
                stored.getStatus());

        assertEquals(
                inProgress.version(),
                stored.getVersion());

        assertNull(stored.getResolvedAt());
    }

    // ==========================================
    // 11. INVALID TRANSITION IS NOT PERSISTED
    // ==========================================

    @Test
    void invalidTransitionLeavesDatabaseUnchanged() {

        DefectResponse assigned = createAssignedDefect();

        assertUpdateRejected(
                HttpStatus.CONFLICT,
                projectId,
                assigned.id(),
                DefectStatus.CLOSED,
                assigned.version(),
                developer.getId());

        Defect stored = reloadDefect(
                assigned.id());

        assertEquals(
                DefectStatus.ASSIGNED,
                stored.getStatus());

        assertEquals(
                assigned.version(),
                stored.getVersion());

        assertNull(stored.getClosedAt());
    }

    // ==========================================
    // 12. MANAGER CANNOT START DEVELOPER WORK
    // ==========================================

    @Test
    void managerCannotStartDeveloperWork() {

        DefectResponse assigned = createAssignedDefect();

        assertUpdateRejected(
                HttpStatus.FORBIDDEN,
                projectId,
                assigned.id(),
                DefectStatus.IN_PROGRESS,
                assigned.version(),
                manager.getId());

        Defect stored = reloadDefect(
                assigned.id());

        assertEquals(
                DefectStatus.ASSIGNED,
                stored.getStatus());
    }

    // ==========================================
    // 13. DIFFERENT DEVELOPER CANNOT START WORK
    // ==========================================

    @Test
    void otherDeveloperCannotStartAssignedDefect() {

        DefectResponse assigned = createAssignedDefect();

        AppUser otherDeveloper = createUser(Role.DEVELOPER);

        Project project = projectRepository
                .findById(projectId)
                .orElseThrow();

        addProjectMember(
                project,
                otherDeveloper,
                ProjectMemberRole.DEVELOPER);

        assertUpdateRejected(
                HttpStatus.FORBIDDEN,
                projectId,
                assigned.id(),
                DefectStatus.IN_PROGRESS,
                assigned.version(),
                otherDeveloper.getId());

        Defect stored = reloadDefect(
                assigned.id());

        assertEquals(
                developer.getId(),
                stored.getAssignedTo().getId());

        assertEquals(
                DefectStatus.ASSIGNED,
                stored.getStatus());
    }

    // ==========================================
    // 14. TESTER CANNOT CLOSE DEFECT
    // ==========================================

    @Test
    void testerCannotCloseVerifiedDefect() {

        DefectResponse verified = createVerifiedDefect();

        assertUpdateRejected(
                HttpStatus.FORBIDDEN,
                projectId,
                verified.id(),
                DefectStatus.CLOSED,
                verified.version(),
                tester.getId());

        Defect stored = reloadDefect(
                verified.id());

        assertEquals(
                DefectStatus.VERIFIED,
                stored.getStatus());

        assertNull(stored.getClosedAt());
    }

    // ==========================================
    // 15. NON-MEMBER CANNOT UPDATE DEFECT
    // ==========================================

    @Test
    void nonMemberCannotUpdateProjectDefect() {

        DefectResponse assigned = createAssignedDefect();

        assertUpdateRejected(
                HttpStatus.NOT_FOUND,
                projectId,
                assigned.id(),
                DefectStatus.IN_PROGRESS,
                assigned.version(),
                outsider.getId());

        Defect stored = reloadDefect(
                assigned.id());

        assertEquals(
                DefectStatus.ASSIGNED,
                stored.getStatus());

        assertEquals(
                assigned.version(),
                stored.getVersion());
    }

    // ==========================================
    // 16. PROJECT ISOLATION
    // ==========================================

    @Test
    void defectCannotBeUpdatedThroughAnotherProject() {

        DefectResponse assigned = createAssignedDefect();

        Project otherProject = createProject();

        assertUpdateRejected(
                HttpStatus.NOT_FOUND,
                otherProject.getId(),
                assigned.id(),
                DefectStatus.IN_PROGRESS,
                assigned.version(),
                manager.getId());

        Defect stored = reloadDefect(
                assigned.id());

        assertEquals(
                projectId,
                stored.getProject().getId());

        assertEquals(
                DefectStatus.ASSIGNED,
                stored.getStatus());
    }

    // ==========================================
    // 17. ARCHIVED PROJECT BLOCKS UPDATES
    // ==========================================

    @Test
    void archivedProjectBlocksStatusUpdates() {

        DefectResponse assigned = createAssignedDefect();

        Project project = projectRepository
                .findById(projectId)
                .orElseThrow();

        project.setStatus(ProjectStatus.ARCHIVED);

        projectRepository.saveAndFlush(project);

        assertUpdateRejected(
                HttpStatus.CONFLICT,
                projectId,
                assigned.id(),
                DefectStatus.IN_PROGRESS,
                assigned.version(),
                developer.getId());

        Defect stored = reloadDefect(
                assigned.id());

        assertEquals(
                DefectStatus.ASSIGNED,
                stored.getStatus());

        assertEquals(
                assigned.version(),
                stored.getVersion());
    }
}
