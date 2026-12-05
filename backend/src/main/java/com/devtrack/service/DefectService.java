
package com.devtrack.service;

import com.devtrack.dto.defect.AssignDefectRequest;
import com.devtrack.dto.defect.DefectCreateRequest;
import com.devtrack.dto.defect.DefectResponse;
import com.devtrack.dto.defect.UpdateDefectStatusRequest;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Defect;
import com.devtrack.entity.DefectActivityHistory;
import com.devtrack.entity.Project;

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

import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.criteria.Predicate;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class DefectService {

    private static final int MAX_PAGE_SIZE = 100;

    private final DefectRepository defectRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;

    private DefectActivityHistoryRepository activityHistoryRepository;

    public DefectService(
            DefectRepository defectRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository) {
        this.defectRepository = defectRepository;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
    }

    // ==========================================
    // ACTIVITY HISTORY DEPENDENCY
    // ==========================================
    //
    // Spring requires this dependency at startup.
    //
    // Setter injection preserves compatibility
    // with existing isolated Mockito tests that
    // construct this service using four dependencies.
    // ==========================================

    @Autowired
    public void setActivityHistoryRepository(
            DefectActivityHistoryRepository repository) {
        this.activityHistoryRepository = Objects.requireNonNull(repository);
    }

    // ==========================================
    // CREATE DEFECT
    // ==========================================

    @Transactional
    public DefectResponse createDefect(
            Long projectId,
            DefectCreateRequest request,
            Long authenticatedUserId) {

        AppUser reporter = requireActiveUser(
                authenticatedUserId);

        Project project = requireProject(projectId);

        requireProjectAccess(projectId, reporter);

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot create defects in an archived project");
        }

        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Defect request is required");
        }

        String title = requireText(
                request.title(),
                200,
                "Title");

        String description = requireText(
                request.description(),
                5000,
                "Description");

        String reproductionSteps = optionalText(
                request.reproductionSteps(),
                5000,
                "Reproduction steps");

        String expectedResult = optionalText(
                request.expectedResult(),
                2000,
                "Expected result");

        String actualResult = optionalText(
                request.actualResult(),
                2000,
                "Actual result");

        String environment = optionalText(
                request.environment(),
                255,
                "Environment");

        LocalDate dueDate = request.dueDate();

        if (dueDate != null &&
                dueDate.isBefore(
                        LocalDate.now(ZoneOffset.UTC))) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Due date cannot be in the past");
        }

        Defect defect = new Defect();

        defect.setProject(project);
        defect.setReportedBy(reporter);

        defect.setTitle(title);
        defect.setDescription(description);

        defect.setReproductionSteps(
                reproductionSteps);

        defect.setExpectedResult(expectedResult);
        defect.setActualResult(actualResult);
        defect.setEnvironment(environment);

        defect.setStatus(DefectStatus.NEW);

        defect.setPriority(
                request.priority() != null
                        ? request.priority()
                        : DefectPriority.MEDIUM);

        defect.setSeverity(
                request.severity() != null
                        ? request.severity()
                        : DefectSeverity.MINOR);

        defect.setDueDate(dueDate);
        defect.setAssignedTo(null);

        // Save defect first so its ID exists
        // before inserting the audit record.

        Defect savedDefect = defectRepository.saveAndFlush(defect);

        // Record CREATED within the same transaction.

        recordActivity(
                savedDefect,
                reporter,
                DefectActivityType.CREATED,
                null,
                DefectStatus.NEW,
                null,
                null);

        return toResponse(savedDefect);
    }

    // ==========================================
    // LIST AND FILTER PROJECT DEFECTS
    // ==========================================

    @Transactional(readOnly = true)
    public Page<DefectResponse> getProjectDefects(
            Long projectId,
            DefectStatus status,
            DefectPriority priority,
            DefectSeverity severity,
            int page,
            int size,
            Long authenticatedUserId) {

        AppUser user = requireActiveUser(
                authenticatedUserId);

        requireProject(projectId);

        requireProjectAccess(projectId, user);

        if (page < 0 ||
                size < 1 ||
                size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page must be non-negative and size must be between 1 and 100");
        }

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(
                        Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id")));

        Specification<Defect> specification = (root, query, criteriaBuilder) -> {

            List<Predicate> predicates = new ArrayList<>();

            predicates.add(
                    criteriaBuilder.equal(
                            root.get("project").get("id"),
                            projectId));

            if (status != null) {
                predicates.add(
                        criteriaBuilder.equal(
                                root.get("status"),
                                status));
            }

            if (priority != null) {
                predicates.add(
                        criteriaBuilder.equal(
                                root.get("priority"),
                                priority));
            }

            if (severity != null) {
                predicates.add(
                        criteriaBuilder.equal(
                                root.get("severity"),
                                severity));
            }

            return criteriaBuilder.and(
                    predicates.toArray(
                            new Predicate[0]));
        };

        Page<Defect> defects = defectRepository.findAll(
                specification,
                pageable);

        return defects.map(this::toResponse);
    }

    // ==========================================
    // ASSIGN OR REASSIGN DEFECT
    // ==========================================

    @Transactional
    public DefectResponse assignDefect(
            Long projectId,
            Long defectId,
            AssignDefectRequest request,
            Long authenticatedUserId) {

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        Project project = requireProject(projectId);

        requireAssignmentPermission(
                projectId,
                actor);

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot assign defects in an archived project");
        }

        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Assignment request is required");
        }

        Long assigneeId = request.assigneeId();

        if (assigneeId == null || assigneeId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A valid assignee ID is required");
        }

        Long expectedVersion = request.expectedVersion();

        if (expectedVersion == null ||
                expectedVersion < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Expected version must be zero or greater");
        }

        if (defectId == null || defectId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Defect not found");
        }

        Defect defect = defectRepository
                .findById(defectId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Defect not found"));

        if (defect.getProject() == null ||
                !projectId.equals(
                        defect.getProject().getId())) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Defect not found");
        }

        if (!expectedVersion.equals(
                defect.getVersion())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Defect has been modified. Refresh and retry.");
        }

        DefectStatus currentStatus = defect.getStatus();

        boolean assignable = currentStatus == DefectStatus.NEW ||
                currentStatus == DefectStatus.TRIAGED ||
                currentStatus == DefectStatus.ASSIGNED ||
                currentStatus == DefectStatus.REOPENED;

        if (!assignable) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Defect cannot be assigned in its current status");
        }

        AppUser assignee = requireEligibleDeveloper(
                projectId,
                assigneeId);

        AppUser previousAssignee = defect.getAssignedTo();

        if (previousAssignee != null &&
                assigneeId.equals(previousAssignee.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Defect is already assigned to this developer");
        }

        // Determine whether the event represents
        // a first assignment or a reassignment.

        DefectActivityType activityType = previousAssignee == null
                ? DefectActivityType.ASSIGNED
                : DefectActivityType.REASSIGNED;

        DefectStatus previousStatus = defect.getStatus();

        defect.setAssignedTo(assignee);
        defect.setStatus(DefectStatus.ASSIGNED);

        try {

            Defect savedDefect = defectRepository.saveAndFlush(defect);

            recordActivity(
                    savedDefect,
                    actor,
                    activityType,
                    previousStatus,
                    DefectStatus.ASSIGNED,
                    previousAssignee,
                    assignee);

            return toResponse(savedDefect);

        } catch (
                OptimisticLockingFailureException | OptimisticLockException exception) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Defect was modified concurrently. Refresh and retry.",
                    exception);
        }
    }

    // ==========================================
    // UPDATE DEFECT STATUS
    // ==========================================

    @Transactional
    public DefectResponse updateDefectStatus(
            Long projectId,
            Long defectId,
            UpdateDefectStatusRequest request,
            Long authenticatedUserId) {

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        Project project = requireProject(projectId);

        requireProjectAccess(projectId, actor);

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot change defects in an archived project");
        }

        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Status update request is required");
        }

        DefectStatus requestedStatus = request.status();

        if (requestedStatus == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Defect status is required");
        }

        Long expectedVersion = request.expectedVersion();

        if (expectedVersion == null ||
                expectedVersion < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Expected version must be zero or greater");
        }

        if (defectId == null || defectId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Defect not found");
        }

        Defect defect = defectRepository
                .findById(defectId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Defect not found"));

        if (defect.getProject() == null ||
                !projectId.equals(
                        defect.getProject().getId())) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Defect not found");
        }

        if (!expectedVersion.equals(
                defect.getVersion())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Defect has been modified. Refresh and retry.");
        }

        DefectStatus currentStatus = defect.getStatus();

        if (!isAllowedStatusTransition(
                currentStatus,
                requestedStatus)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Invalid defect status transition");
        }

        requireStatusTransitionPermission(
                projectId,
                defect,
                actor,
                currentStatus,
                requestedStatus);

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        if (requestedStatus == DefectStatus.RESOLVED) {
            defect.setResolvedAt(now);
            defect.setClosedAt(null);
        }

        if (requestedStatus == DefectStatus.CLOSED) {
            defect.setClosedAt(now);
        }

        if (requestedStatus == DefectStatus.REOPENED) {
            defect.setResolvedAt(null);
            defect.setClosedAt(null);
        }

        // Capture assignment state for the audit event.

        AppUser currentAssignee = defect.getAssignedTo();

        defect.setStatus(requestedStatus);

        try {

            Defect savedDefect = defectRepository.saveAndFlush(defect);

            recordActivity(
                    savedDefect,
                    actor,
                    DefectActivityType.STATUS_CHANGED,
                    currentStatus,
                    requestedStatus,
                    currentAssignee,
                    currentAssignee);

            return toResponse(savedDefect);

        } catch (
                OptimisticLockingFailureException | OptimisticLockException exception) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Defect was modified concurrently. Refresh and retry.",
                    exception);
        }
    }

    // ==========================================
    // RECORD DEFECT ACTIVITY
    // ==========================================
    //
    // Called only after a successful defect save.
    // The caller's @Transactional method controls
    // the transaction boundary.
    //
    // Existing isolated unit tests do not inject
    // this new repository. The real Spring bean
    // always receives it through required injection.
    // ==========================================

    private void recordActivity(
            Defect defect,
            AppUser actor,
            DefectActivityType eventType,
            DefectStatus oldStatus,
            DefectStatus newStatus,
            AppUser oldAssignee,
            AppUser newAssignee) {

        if (activityHistoryRepository == null) {
            // Compatibility with legacy constructor-only
            // Mockito tests. Spring application startup
            // requires the repository to be injected.
            return;
        }

        DefectActivityHistory activity = new DefectActivityHistory();

        activity.setDefect(defect);
        activity.setActor(actor);

        activity.setEventType(eventType);

        activity.setOldStatus(oldStatus);
        activity.setNewStatus(newStatus);

        activity.setOldAssignee(oldAssignee);
        activity.setNewAssignee(newAssignee);

        // occurredAt is populated automatically
        // by DefectActivityHistory @PrePersist.

        activityHistoryRepository.saveAndFlush(
                activity);
    }

    // ==========================================
    // VALIDATE STATUS TRANSITIONS
    // ==========================================

    private boolean isAllowedStatusTransition(
            DefectStatus current,
            DefectStatus requested) {

        if (current == null || requested == null) {
            return false;
        }

        if (current == requested) {
            return false;
        }

        return switch (current) {

            case NEW ->
                requested == DefectStatus.TRIAGED ||
                        requested == DefectStatus.REJECTED;

            case ASSIGNED ->
                requested == DefectStatus.IN_PROGRESS;

            case IN_PROGRESS ->
                requested == DefectStatus.RESOLVED;

            case RESOLVED ->
                requested == DefectStatus.VERIFIED ||
                        requested == DefectStatus.REOPENED;

            case VERIFIED ->
                requested == DefectStatus.CLOSED ||
                        requested == DefectStatus.REOPENED;

            case REOPENED ->
                requested == DefectStatus.IN_PROGRESS;

            case TRIAGED, CLOSED, REJECTED -> false;
        };
    }

    // ==========================================
    // STATUS TRANSITION AUTHORIZATION
    // ==========================================

    private void requireStatusTransitionPermission(
            Long projectId,
            Defect defect,
            AppUser actor,
            DefectStatus current,
            DefectStatus requested) {

        boolean managerAction = (current == DefectStatus.NEW &&
                (requested == DefectStatus.TRIAGED ||
                        requested == DefectStatus.REJECTED))
                ||
                (current == DefectStatus.VERIFIED &&
                        requested == DefectStatus.CLOSED);

        if (managerAction) {
            requireWorkflowManager(projectId, actor);
            return;
        }

        boolean developerAction = (current == DefectStatus.ASSIGNED &&
                requested == DefectStatus.IN_PROGRESS) ||
                (current == DefectStatus.IN_PROGRESS &&
                        requested == DefectStatus.RESOLVED)
                ||
                (current == DefectStatus.REOPENED &&
                        requested == DefectStatus.IN_PROGRESS);

        if (developerAction) {
            requireAssignedDeveloper(
                    projectId,
                    defect,
                    actor);
            return;
        }

        boolean reviewAction = (current == DefectStatus.RESOLVED &&
                (requested == DefectStatus.VERIFIED ||
                        requested == DefectStatus.REOPENED))
                ||
                (current == DefectStatus.VERIFIED &&
                        requested == DefectStatus.REOPENED);

        if (reviewAction) {
            requireWorkflowReviewer(projectId, actor);
            return;
        }

        throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Invalid defect status transition");
    }

    // ==========================================
    // REQUIRE WORKFLOW MANAGER
    // ==========================================

    private void requireWorkflowManager(
            Long projectId,
            AppUser actor) {

        if (actor.getRole() == Role.ADMIN) {
            return;
        }

        if (actor.getRole() != Role.PROJECT_MANAGER) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Project manager permission is required");
        }

        boolean activeManager = projectMemberRepository
                .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                        projectId,
                        actor.getId(),
                        ProjectMemberRole.PROJECT_MANAGER);

        if (!activeManager) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Active project manager membership is required");
        }
    }

    // ==========================================
    // REQUIRE ASSIGNED DEVELOPER
    // ==========================================

    private void requireAssignedDeveloper(
            Long projectId,
            Defect defect,
            AppUser actor) {

        if (actor.getRole() != Role.DEVELOPER) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the assigned developer can perform this transition");
        }

        AppUser assignedDeveloper = defect.getAssignedTo();

        if (assignedDeveloper == null ||
                !actor.getId().equals(
                        assignedDeveloper.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not assigned to this defect");
        }

        boolean activeDeveloper = projectMemberRepository
                .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                        projectId,
                        actor.getId(),
                        ProjectMemberRole.DEVELOPER);

        if (!activeDeveloper) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Active developer membership is required");
        }
    }

    // ==========================================
    // REQUIRE WORKFLOW REVIEWER
    // ==========================================

    private void requireWorkflowReviewer(
            Long projectId,
            AppUser actor) {

        if (actor.getRole() == Role.ADMIN) {
            return;
        }

        ProjectMemberRole requiredMemberRole;

        if (actor.getRole() == Role.PROJECT_MANAGER) {

            requiredMemberRole = ProjectMemberRole.PROJECT_MANAGER;

        } else if (actor.getRole() == Role.TESTER) {

            requiredMemberRole = ProjectMemberRole.TESTER;

        } else {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only testers and project managers can review defects");
        }

        boolean activeReviewer = projectMemberRepository
                .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                        projectId,
                        actor.getId(),
                        requiredMemberRole);

        if (!activeReviewer) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Active reviewer membership is required");
        }
    }

    // ==========================================
    // VERIFY ASSIGNMENT PERMISSIONS
    // ==========================================

    private void requireAssignmentPermission(
            Long projectId,
            AppUser actor) {

        if (actor.getRole() == Role.ADMIN) {
            return;
        }

        if (actor.getRole() != Role.PROJECT_MANAGER) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only project managers can assign defects");
        }

        boolean activeProjectManager = projectMemberRepository
                .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                        projectId,
                        actor.getId(),
                        ProjectMemberRole.PROJECT_MANAGER);

        if (!activeProjectManager) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You cannot assign defects in this project");
        }
    }

    // ==========================================
    // VERIFY ELIGIBLE DEVELOPER
    // ==========================================

    private AppUser requireEligibleDeveloper(
            Long projectId,
            Long assigneeId) {

        AppUser assignee = userRepository
                .findById(assigneeId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Assignee is not an eligible developer"));

        if (!assignee.isEnabled()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Assignee account is disabled");
        }

        if (assignee.getRole() != Role.DEVELOPER) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Assignee must have the DEVELOPER role");
        }

        boolean activeDeveloper = projectMemberRepository
                .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                        projectId,
                        assigneeId,
                        ProjectMemberRole.DEVELOPER);

        if (!activeDeveloper) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Assignee must be an active project developer");
        }

        return assignee;
    }

    // ==========================================
    // REQUIRE ACTIVE AUTHENTICATED USER
    // ==========================================

    private AppUser requireActiveUser(
            Long authenticatedUserId) {

        if (authenticatedUserId == null ||
                authenticatedUserId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required");
        }

        AppUser user = userRepository
                .findById(authenticatedUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authenticated user not found"));

        if (!user.isEnabled()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "User account is disabled");
        }

        return user;
    }

    // ==========================================
    // REQUIRE PROJECT
    // ==========================================

    private Project requireProject(Long projectId) {

        if (projectId == null || projectId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Project not found");
        }

        return projectRepository
                .findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Project not found"));
    }

    // ==========================================
    // VERIFY PROJECT ACCESS
    // ==========================================

    private void requireProjectAccess(
            Long projectId,
            AppUser user) {

        if (user.getRole() == Role.ADMIN) {
            return;
        }

        boolean activeMember = projectMemberRepository
                .existsByProject_IdAndUser_IdAndActiveTrue(
                        projectId,
                        user.getId());

        if (!activeMember) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Project not found");
        }
    }

    // ==========================================
    // REQUIRED TEXT VALIDATION
    // ==========================================

    private String requireText(
            String value,
            int maxLength,
            String fieldName) {

        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    fieldName + " is required");
        }

        String normalized = value.trim();

        if (normalized.length() > maxLength) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    fieldName + " exceeds " +
                            maxLength + " characters");
        }

        return normalized;
    }

    // ==========================================
    // OPTIONAL TEXT VALIDATION
    // ==========================================

    private String optionalText(
            String value,
            int maxLength,
            String fieldName) {

        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized = value.trim();

        if (normalized.length() > maxLength) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    fieldName + " exceeds " +
                            maxLength + " characters");
        }

        return normalized;
    }

    // ==========================================
    // ENTITY TO API RESPONSE
    // ==========================================

    private DefectResponse toResponse(
            Defect defect) {

        AppUser reporter = defect.getReportedBy();
        AppUser assignee = defect.getAssignedTo();
        Project project = defect.getProject();

        return new DefectResponse(

                defect.getId(),

                project.getId(),
                project.getProjectKey(),

                defect.getTitle(),
                defect.getDescription(),

                defect.getReproductionSteps(),
                defect.getExpectedResult(),
                defect.getActualResult(),
                defect.getEnvironment(),

                defect.getStatus(),
                defect.getPriority(),
                defect.getSeverity(),

                reporter.getId(),
                reporter.getFullName(),

                assignee != null
                        ? assignee.getId()
                        : null,

                assignee != null
                        ? assignee.getFullName()
                        : null,

                defect.getDueDate(),

                defect.getCreatedAt(),
                defect.getUpdatedAt(),
                defect.getResolvedAt(),
                defect.getClosedAt(),

                defect.getVersion());
    }
}
