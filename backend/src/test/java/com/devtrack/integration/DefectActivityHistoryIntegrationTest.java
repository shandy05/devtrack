
package com.devtrack.integration;

import com.devtrack.dto.defect.AssignDefectRequest;
import com.devtrack.dto.defect.DefectCreateRequest;
import com.devtrack.dto.defect.DefectResponse;
import com.devtrack.dto.defect.UpdateDefectStatusRequest;
import com.devtrack.dto.project.ProjectCreateRequest;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Defect;
import com.devtrack.entity.DefectActivityHistory;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectMember;

import com.devtrack.enums.DefectActivityType;
import com.devtrack.enums.DefectPriority;
import com.devtrack.enums.DefectSeverity;
import com.devtrack.enums.DefectStatus;
import com.devtrack.enums.ProjectMemberRole;
import com.devtrack.enums.ProjectStatus;
import com.devtrack.enums.Role;

import com.devtrack.repository.DefectActivityHistoryRepository;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class DefectActivityHistoryIntegrationTest {

    @Autowired
    private DefectService defectService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private DefectActivityHistoryRepository activityRepository;

    @Autowired
    private DefectRepository defectRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectMemberRepository projectMemberRepository;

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

        // ProjectService creates the manager's
        // initial project membership.

        addMember(
                project,
                developer,
                ProjectMemberRole.DEVELOPER);

        addMember(
                project,
                tester,
                ProjectMemberRole.TESTER);

        entityManager.flush();
        entityManager.clear();
    }

    // ==========================================
    // TEST DATA HELPERS
    // ==========================================

    private AppUser createUser(Role role) {

        String unique = UUID.randomUUID()
                .toString()
                .replace("-", "");

        AppUser user = new AppUser();

        user.setFullName("Audit " + role.name());

        user.setEmail(
                "audit-" + unique + "@example.com");

        user.setPasswordHash(
                "unused-test-password-hash");

        user.setRole(role);
        user.setEnabled(true);

        return userRepository.saveAndFlush(user);
    }

    private Project createProject() {

        String key = "DT" + UUID.randomUUID()
                .toString()
                .substring(0, 6)
                .toUpperCase();

        ProjectCreateRequest request = new ProjectCreateRequest(
                key,
                "Audit Integration Project",
                "Tests automatic defect history",
                null,
                null);

        projectService.createProject(
                request,
                manager.getId());

        return projectRepository.findAll()
                .stream()
                .filter(project -> key.equals(project.getProjectKey()))
                .findFirst()
                .orElseThrow();
    }

    private void addMember(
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

    private DefectResponse createDefect() {

        DefectCreateRequest request = new DefectCreateRequest(
                "Audit integration defect",
                "Verify persisted activity records",
                "Reproduce the issue",
                "Operation should succeed",
                "Operation fails",
                "Integration test",
                DefectPriority.HIGH,
                DefectSeverity.MAJOR,
                null);

        return defectService.createDefect(
                projectId,
                request,
                developer.getId());
    }

    private DefectResponse assign(
            DefectResponse defect,
            Long assigneeId) {

        return defectService.assignDefect(
                projectId,
                defect.id(),
                new AssignDefectRequest(
                        assigneeId,
                        defect.version()),
                manager.getId());
    }

    private DefectResponse assignedDefect() {

        return assign(
                createDefect(),
                developer.getId());
    }

    private DefectResponse changeStatus(
            DefectResponse defect,
            DefectStatus status,
            Long actorId) {

        return defectService.updateDefectStatus(
                projectId,
                defect.id(),
                new UpdateDefectStatusRequest(
                        status,
                        defect.version()),
                actorId);
    }

    private DefectResponse inProgressDefect() {

        return changeStatus(
                assignedDefect(),
                DefectStatus.IN_PROGRESS,
                developer.getId());
    }

    private DefectResponse resolvedDefect() {

        return changeStatus(
                inProgressDefect(),
                DefectStatus.RESOLVED,
                developer.getId());
    }

    private DefectResponse verifiedDefect() {

        return changeStatus(
                resolvedDefect(),
                DefectStatus.VERIFIED,
                tester.getId());
    }

    // ==========================================
    // DATABASE RELOAD HELPERS
    // ==========================================

    private List<DefectActivityHistory> activities(
            Long defectId) {

        entityManager.flush();
        entityManager.clear();

        return activityRepository
                .findByDefect_IdOrderByOccurredAtDescIdDesc(
                        defectId,
                        PageRequest.of(0, 100))
                .getContent();
    }

    private DefectActivityHistory latestActivity(
            Long defectId) {

        List<DefectActivityHistory> history = activities(defectId);

        assertFalse(history.isEmpty());

        return history.get(0);
    }

    private long activityCount(Long defectId) {

        return activityRepository.countByDefect_Id(
                defectId);
    }

    private Defect reloadDefect(Long defectId) {

        entityManager.flush();
        entityManager.clear();

        return defectRepository
                .findById(defectId)
                .orElseThrow();
    }

    private void assertRejected(
            HttpStatus expectedStatus,
            Long defectId,
            DefectStatus requestedStatus,
            Long expectedVersion,
            Long actorId) {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> defectService.updateDefectStatus(
                        projectId,
                        defectId,
                        new UpdateDefectStatusRequest(
                                requestedStatus,
                                expectedVersion),
                        actorId));

        assertEquals(
                expectedStatus,
                exception.getStatusCode());
    }

    // ==========================================
    // 1. CREATED EVENT
    // ==========================================

    @Test
    void creatingDefectPersistsCreatedEvent() {

        DefectResponse created = createDefect();

        DefectActivityHistory activity = latestActivity(created.id());

        assertEquals(
                DefectActivityType.CREATED,
                activity.getEventType());

        assertEquals(
                created.id(),
                activity.getDefect().getId());

        assertEquals(
                developer.getId(),
                activity.getActor().getId());

        assertNull(activity.getOldStatus());

        assertEquals(
                DefectStatus.NEW,
                activity.getNewStatus());

        assertNull(activity.getOldAssignee());
        assertNull(activity.getNewAssignee());

        assertNotNull(activity.getOccurredAt());

        assertEquals(1L, activityCount(created.id()));
    }

    // ==========================================
    // 2. FIRST ASSIGNMENT EVENT
    // ==========================================

    @Test
    void firstAssignmentPersistsAssignedEvent() {

        DefectResponse assigned = assignedDefect();

        DefectActivityHistory activity = latestActivity(assigned.id());

        assertEquals(
                DefectActivityType.ASSIGNED,
                activity.getEventType());

        assertEquals(
                manager.getId(),
                activity.getActor().getId());

        assertEquals(
                DefectStatus.NEW,
                activity.getOldStatus());

        assertEquals(
                DefectStatus.ASSIGNED,
                activity.getNewStatus());

        assertNull(activity.getOldAssignee());

        assertEquals(
                developer.getId(),
                activity.getNewAssignee().getId());

        assertEquals(2L, activityCount(assigned.id()));
    }

    // ==========================================
    // 3. IN_PROGRESS EVENT
    // ==========================================

    @Test
    void startingWorkPersistsStatusChangedEvent() {

        DefectResponse inProgress = inProgressDefect();

        DefectActivityHistory activity = latestActivity(inProgress.id());

        assertEquals(
                DefectActivityType.STATUS_CHANGED,
                activity.getEventType());

        assertEquals(
                DefectStatus.ASSIGNED,
                activity.getOldStatus());

        assertEquals(
                DefectStatus.IN_PROGRESS,
                activity.getNewStatus());

        assertEquals(
                developer.getId(),
                activity.getActor().getId());

        assertEquals(
                developer.getId(),
                activity.getOldAssignee().getId());

        assertEquals(
                developer.getId(),
                activity.getNewAssignee().getId());

        assertEquals(
                3L,
                activityCount(inProgress.id()));
    }

    // ==========================================
    // 4. RESOLVED EVENT
    // ==========================================

    @Test
    void resolvingDefectPersistsStatusHistory() {

        DefectResponse resolved = resolvedDefect();

        DefectActivityHistory activity = latestActivity(resolved.id());

        assertEquals(
                DefectActivityType.STATUS_CHANGED,
                activity.getEventType());

        assertEquals(
                DefectStatus.IN_PROGRESS,
                activity.getOldStatus());

        assertEquals(
                DefectStatus.RESOLVED,
                activity.getNewStatus());

        assertEquals(
                developer.getId(),
                activity.getActor().getId());

        Defect stored = reloadDefect(resolved.id());

        assertEquals(
                DefectStatus.RESOLVED,
                stored.getStatus());

        assertNotNull(stored.getResolvedAt());

        assertEquals(4L, activityCount(resolved.id()));
    }

    // ==========================================
    // 5. TRIAGED EVENT
    // ==========================================

    @Test
    void managerTriageCreatesStatusHistory() {

        DefectResponse created = createDefect();

        DefectResponse triaged = changeStatus(
                created,
                DefectStatus.TRIAGED,
                manager.getId());

        DefectActivityHistory activity = latestActivity(triaged.id());

        assertEquals(
                DefectActivityType.STATUS_CHANGED,
                activity.getEventType());

        assertEquals(
                DefectStatus.NEW,
                activity.getOldStatus());

        assertEquals(
                DefectStatus.TRIAGED,
                activity.getNewStatus());

        assertEquals(
                manager.getId(),
                activity.getActor().getId());

        assertNull(activity.getNewAssignee());
        assertEquals(2L, activityCount(triaged.id()));
    }

    // ==========================================
    // 6. VERIFIED EVENT
    // ==========================================

    @Test
    void testerVerificationCreatesHistory() {

        DefectResponse verified = verifiedDefect();

        DefectActivityHistory activity = latestActivity(verified.id());

        assertEquals(
                DefectActivityType.STATUS_CHANGED,
                activity.getEventType());

        assertEquals(
                DefectStatus.RESOLVED,
                activity.getOldStatus());

        assertEquals(
                DefectStatus.VERIFIED,
                activity.getNewStatus());

        assertEquals(
                tester.getId(),
                activity.getActor().getId());

        assertEquals(5L, activityCount(verified.id()));
    }

    // ==========================================
    // 7. REOPENED EVENT
    // ==========================================

    @Test
    void reopeningDefectCreatesHistory() {

        DefectResponse resolved = resolvedDefect();

        DefectResponse reopened = changeStatus(
                resolved,
                DefectStatus.REOPENED,
                tester.getId());

        DefectActivityHistory activity = latestActivity(reopened.id());

        assertEquals(
                DefectActivityType.STATUS_CHANGED,
                activity.getEventType());

        assertEquals(
                DefectStatus.RESOLVED,
                activity.getOldStatus());

        assertEquals(
                DefectStatus.REOPENED,
                activity.getNewStatus());

        assertEquals(
                tester.getId(),
                activity.getActor().getId());

        Defect stored = reloadDefect(reopened.id());

        assertNull(stored.getResolvedAt());
        assertNull(stored.getClosedAt());

        assertEquals(5L, activityCount(reopened.id()));
    }

    // ==========================================
    // 8. CLOSED EVENT
    // ==========================================

    @Test
    void closingDefectCreatesHistory() {

        DefectResponse verified = verifiedDefect();

        DefectResponse closed = changeStatus(
                verified,
                DefectStatus.CLOSED,
                manager.getId());

        DefectActivityHistory activity = latestActivity(closed.id());

        assertEquals(
                DefectActivityType.STATUS_CHANGED,
                activity.getEventType());

        assertEquals(
                DefectStatus.VERIFIED,
                activity.getOldStatus());

        assertEquals(
                DefectStatus.CLOSED,
                activity.getNewStatus());

        assertEquals(
                manager.getId(),
                activity.getActor().getId());

        Defect stored = reloadDefect(closed.id());

        assertNotNull(stored.getClosedAt());

        assertEquals(6L, activityCount(closed.id()));
    }

    // ==========================================
    // 9. REASSIGNMENT EVENT
    // ==========================================

    @Test
    void reassignmentRecordsOldAndNewDevelopers() {

        DefectResponse assigned = assignedDefect();

        Project project = projectRepository
                .findById(projectId)
                .orElseThrow();

        addMember(
                project,
                outsider,
                ProjectMemberRole.DEVELOPER);

        DefectResponse reassigned = assign(
                assigned,
                outsider.getId());

        DefectActivityHistory activity = latestActivity(reassigned.id());

        assertEquals(
                DefectActivityType.REASSIGNED,
                activity.getEventType());

        assertEquals(
                developer.getId(),
                activity.getOldAssignee().getId());

        assertEquals(
                outsider.getId(),
                activity.getNewAssignee().getId());

        assertEquals(
                DefectStatus.ASSIGNED,
                activity.getOldStatus());

        assertEquals(
                DefectStatus.ASSIGNED,
                activity.getNewStatus());

        assertEquals(
                manager.getId(),
                activity.getActor().getId());

        assertEquals(
                outsider.getId(),
                reloadDefect(reassigned.id())
                        .getAssignedTo()
                        .getId());

        assertEquals(3L, activityCount(reassigned.id()));
    }

    // ==========================================
    // 10. HISTORY PAGINATION AND SORTING
    // ==========================================

    @Test
    void historyPaginationReturnsNewestFirst() {

        DefectResponse inProgress = inProgressDefect();

        entityManager.flush();
        entityManager.clear();

        Page<DefectActivityHistory> page = activityRepository
                .findByDefect_IdOrderByOccurredAtDescIdDesc(
                        inProgress.id(),
                        PageRequest.of(0, 2));

        assertEquals(3L, page.getTotalElements());
        assertEquals(2, page.getTotalPages());
        assertEquals(2, page.getContent().size());

        assertEquals(
                DefectActivityType.STATUS_CHANGED,
                page.getContent().get(0).getEventType());

        assertEquals(
                DefectActivityType.ASSIGNED,
                page.getContent().get(1).getEventType());

        assertEquals(
                3L,
                activityCount(inProgress.id()));
    }

    // ==========================================
    // 11. STALE UPDATE CREATES NO HISTORY
    // ==========================================

    @Test
    void staleStatusUpdateCreatesNoActivity() {

        DefectResponse assigned = assignedDefect();

        long before = activityCount(assigned.id());

        assertRejected(
                HttpStatus.CONFLICT,
                assigned.id(),
                DefectStatus.IN_PROGRESS,
                0L,
                developer.getId());

        assertEquals(
                before,
                activityCount(assigned.id()));

        assertEquals(
                DefectStatus.ASSIGNED,
                reloadDefect(assigned.id()).getStatus());
    }

    // ==========================================
    // 12. INVALID TRANSITION CREATES NO HISTORY
    // ==========================================

    @Test
    void invalidTransitionCreatesNoActivity() {

        DefectResponse assigned = assignedDefect();

        long before = activityCount(assigned.id());

        assertRejected(
                HttpStatus.CONFLICT,
                assigned.id(),
                DefectStatus.CLOSED,
                assigned.version(),
                developer.getId());

        assertEquals(
                before,
                activityCount(assigned.id()));

        assertEquals(
                DefectStatus.ASSIGNED,
                reloadDefect(assigned.id()).getStatus());
    }

    // ==========================================
    // 13. UNAUTHORIZED MANAGER CREATES NO HISTORY
    // ==========================================

    @Test
    void unauthorizedWorkflowActionCreatesNoActivity() {

        DefectResponse assigned = assignedDefect();

        assertRejected(
                HttpStatus.FORBIDDEN,
                assigned.id(),
                DefectStatus.IN_PROGRESS,
                assigned.version(),
                manager.getId());

        assertEquals(2L, activityCount(assigned.id()));

        assertEquals(
                DefectStatus.ASSIGNED,
                reloadDefect(assigned.id()).getStatus());
    }

    // ==========================================
    // 14. NON-MEMBER CREATES NO HISTORY
    // ==========================================

    @Test
    void nonMemberCannotGenerateStatusHistory() {

        DefectResponse assigned = assignedDefect();

        assertRejected(
                HttpStatus.NOT_FOUND,
                assigned.id(),
                DefectStatus.IN_PROGRESS,
                assigned.version(),
                outsider.getId());

        assertEquals(2L, activityCount(assigned.id()));
    }

    // ==========================================
    // 15. ARCHIVED PROJECT CREATES NO HISTORY
    // ==========================================

    @Test
    void archivedProjectRejectsUpdateWithoutActivity() {

        DefectResponse created = createDefect();

        Project project = projectRepository
                .findById(projectId)
                .orElseThrow();

        project.setStatus(ProjectStatus.ARCHIVED);

        projectRepository.saveAndFlush(project);

        assertRejected(
                HttpStatus.CONFLICT,
                created.id(),
                DefectStatus.TRIAGED,
                created.version(),
                manager.getId());

        assertEquals(1L, activityCount(created.id()));

        assertEquals(
                DefectStatus.NEW,
                reloadDefect(created.id()).getStatus());
    }

    // ==========================================
    // 16. DUPLICATE ASSIGNMENT CREATES NO HISTORY
    // ==========================================

    @Test
    void duplicateAssignmentCreatesNoActivity() {

        DefectResponse assigned = assignedDefect();

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> assign(
                        assigned,
                        developer.getId()));

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode());

        assertEquals(2L, activityCount(assigned.id()));

        assertEquals(
                assigned.version(),
                reloadDefect(assigned.id()).getVersion());
    }

    // ==========================================
    // 17. TRANSACTION ROLLBACK
    // ==========================================

    @Test
    void rollingBackTransactionRemovesDefectAndActivity() {

        DefectResponse assigned = assignedDefect();

        Long defectId = assigned.id();

        // Within this transaction, both the
        // defect and its audit events exist.

        assertEquals(2L, activityCount(defectId));

        assertTrue(defectRepository.existsById(defectId));

        entityManager.flush();

        // Roll back the entire test transaction,
        // including the newly created defect,
        // users, project, and audit records.

        TestTransaction.flagForRollback();
        TestTransaction.end();

        assertFalse(TestTransaction.isActive());

        // These repository reads start after
        // rollback, in fresh database transactions.

        assertFalse(
                defectRepository.existsById(defectId));

        assertEquals(
                0L,
                activityRepository.countByDefect_Id(
                        defectId));
    }
}
