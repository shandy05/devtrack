
package com.devtrack.service;

import com.devtrack.dto.release.ChangeReleaseStatusRequest;
import com.devtrack.dto.release.CreateProjectReleaseRequest;
import com.devtrack.dto.release.ProjectReleaseResponse;
import com.devtrack.dto.release.UpdateProjectReleaseRequest;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectRelease;

import com.devtrack.enums.DefectStatus;
import com.devtrack.enums.ProjectStatus;
import com.devtrack.enums.ReleaseStatus;
import com.devtrack.enums.Role;

import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectReleaseRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;

import jakarta.persistence.OptimisticLockException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Set;

@Service
public class ProjectReleaseService {

    private static final int MAX_NAME_LENGTH = 150;
    private static final int MAX_VERSION_LABEL_LENGTH = 64;
    private static final int MAX_DESCRIPTION_LENGTH = 10000;
    private static final int MAX_PAGE_SIZE = 100;

    // ==========================================
    // RELEASE READINESS POLICY - NEW
    // ==========================================
    //
    // VERIFIED: QA has verified the fix.
    // CLOSED: Defect is completed.
    // REJECTED: Defect is not accepted for fixing.
    //
    // All other statuses block finalization,
    // including RESOLVED and REOPENED.
    // ==========================================

    private static final Set<DefectStatus> RELEASE_READY_DEFECT_STATUSES = Set.of(
            DefectStatus.VERIFIED,
            DefectStatus.CLOSED,
            DefectStatus.REJECTED);

    private final ProjectReleaseRepository releaseRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;

    public ProjectReleaseService(
            ProjectReleaseRepository releaseRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository) {
        this.releaseRepository = releaseRepository;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
    }

    // ==========================================
    // CREATE RELEASE
    // ==========================================

    @Transactional
    public ProjectReleaseResponse createRelease(
            Long projectId,
            CreateProjectReleaseRequest request,
            Long authenticatedUserId) {

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        Project project = requireProject(projectId);

        requireProjectAccess(projectId, actor);
        requireReleaseManager(actor);
        requireEditableProject(project);

        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Release request is required");
        }

        String name = normalizeRequired(
                request.name(),
                "Release name",
                MAX_NAME_LENGTH);

        String versionLabel = normalizeRequired(
                request.versionLabel(),
                "Version label",
                MAX_VERSION_LABEL_LENGTH);

        String description = normalizeDescription(
                request.description());

        if (releaseRepository
                .existsByProject_IdAndVersionLabel(
                        projectId,
                        versionLabel)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A release with this version label already exists in the project");
        }

        ProjectRelease release = new ProjectRelease();

        release.setProject(project);
        release.setCreatedBy(actor);
        release.setName(name);
        release.setVersionLabel(versionLabel);
        release.setDescription(description);

        release.setPlannedReleaseAt(
                request.plannedReleaseAt());

        release.setStatus(ReleaseStatus.DRAFT);
        release.setReleasedAt(null);

        try {

            ProjectRelease saved = releaseRepository.saveAndFlush(release);

            return toResponse(saved);

        } catch (DataIntegrityViolationException exception) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Release conflicts with an existing record or database constraint",
                    exception);
        }
    }

    // ==========================================
    // LIST RELEASES
    // ==========================================

    @Transactional(readOnly = true)
    public Page<ProjectReleaseResponse> getProjectReleases(
            Long projectId,
            int page,
            int size,
            Long authenticatedUserId) {

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        requireProject(projectId);
        requireProjectAccess(projectId, actor);

        validatePagination(page, size);

        Page<ProjectRelease> releases = releaseRepository
                .findByProject_IdOrderByCreatedAtDescIdDesc(
                        projectId,
                        PageRequest.of(page, size));

        return releases.map(this::toResponse);
    }

    // ==========================================
    // GET RELEASE BY ID
    // ==========================================

    @Transactional(readOnly = true)
    public ProjectReleaseResponse getReleaseById(
            Long projectId,
            Long releaseId,
            Long authenticatedUserId) {

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        requireProject(projectId);
        requireProjectAccess(projectId, actor);

        ProjectRelease release = requireRelease(
                projectId,
                releaseId);

        return toResponse(release);
    }

    // ==========================================
    // UPDATE RELEASE METADATA
    // ==========================================

    @Transactional
    public ProjectReleaseResponse updateRelease(
            Long projectId,
            Long releaseId,
            UpdateProjectReleaseRequest request,
            Long authenticatedUserId) {

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        Project project = requireProject(projectId);

        requireProjectAccess(projectId, actor);
        requireReleaseManager(actor);
        requireEditableProject(project);

        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Release update request is required");
        }

        validateExpectedVersion(
                request.expectedVersion());

        ProjectRelease release = requireRelease(
                projectId,
                releaseId);

        if (release.getStatus() != ReleaseStatus.DRAFT &&
                release.getStatus() != ReleaseStatus.PLANNED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Release metadata cannot be changed in its current status");
        }

        requireMatchingVersion(
                release,
                request.expectedVersion());

        String name = normalizeRequired(
                request.name(),
                "Release name",
                MAX_NAME_LENGTH);

        String versionLabel = normalizeRequired(
                request.versionLabel(),
                "Version label",
                MAX_VERSION_LABEL_LENGTH);

        String description = normalizeDescription(
                request.description());

        if (release.getStatus() == ReleaseStatus.PLANNED &&
                request.plannedReleaseAt() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A planned release must have a planned release date");
        }

        if (!versionLabel.equals(release.getVersionLabel()) &&
                releaseRepository
                        .existsByProject_IdAndVersionLabel(
                                projectId,
                                versionLabel)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A release with this version label already exists in the project");
        }

        release.setName(name);
        release.setVersionLabel(versionLabel);
        release.setDescription(description);

        release.setPlannedReleaseAt(
                request.plannedReleaseAt());

        return saveUpdatedRelease(release);
    }

    // ==========================================
    // CHANGE RELEASE STATUS
    // ==========================================

    @Transactional
    public ProjectReleaseResponse changeReleaseStatus(
            Long projectId,
            Long releaseId,
            ChangeReleaseStatusRequest request,
            Long authenticatedUserId) {

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        Project project = requireProject(projectId);

        requireProjectAccess(projectId, actor);
        requireReleaseManager(actor);
        requireEditableProject(project);

        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Release status request is required");
        }

        if (request.status() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Target release status is required");
        }

        validateExpectedVersion(
                request.expectedVersion());

        ProjectRelease release = requireRelease(
                projectId,
                releaseId);

        requireMatchingVersion(
                release,
                request.expectedVersion());

        ReleaseStatus currentStatus = release.getStatus();

        ReleaseStatus targetStatus = request.status();

        validateStatusTransition(
                currentStatus,
                targetStatus);

        if (targetStatus != ReleaseStatus.PLANNED &&
                request.plannedReleaseAt() != null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Planned release date can only be supplied when scheduling");
        }

        // ======================================
        // SCHEDULE RELEASE
        // ======================================

        if (targetStatus == ReleaseStatus.PLANNED) {

            OffsetDateTime plannedAt = request.plannedReleaseAt() != null
                    ? request.plannedReleaseAt()
                    : release.getPlannedReleaseAt();

            if (plannedAt == null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "A planned release date is required");
            }

            OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

            if (!plannedAt.isAfter(now)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Planned release date must be in the future");
            }

            release.setPlannedReleaseAt(plannedAt);
        }

        // ======================================
        // FINALIZE RELEASE - NEW READINESS GATE
        // ======================================
        //
        // Only VERIFIED, CLOSED and REJECTED
        // linked defects are acceptable.
        //
        // Any other linked defect blocks the
        // transition to RELEASED.
        // ======================================

        if (targetStatus == ReleaseStatus.RELEASED) {

            validateReleaseReadiness(release);

            release.setReleasedAt(
                    OffsetDateTime.now(ZoneOffset.UTC));

        } else {

            release.setReleasedAt(null);
        }

        release.setStatus(targetStatus);

        return saveUpdatedRelease(release);
    }

    // ==========================================
    // VALIDATE RELEASE READINESS - NEW
    // ==========================================

    private void validateReleaseReadiness(
            ProjectRelease release) {

        long unreadyDefectCount = releaseRepository.countUnreadyDefects(
                release.getId(),
                RELEASE_READY_DEFECT_STATUSES);

        if (unreadyDefectCount > 0) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Release cannot be finalized: "
                            + unreadyDefectCount
                            + " linked defect(s) are not verified, closed, or rejected");
        }
    }

    // ==========================================
    // VALIDATE LIFECYCLE TRANSITION
    // ==========================================

    private void validateStatusTransition(
            ReleaseStatus current,
            ReleaseStatus target) {

        boolean allowed = switch (current) {

            case DRAFT ->
                target == ReleaseStatus.PLANNED ||
                        target == ReleaseStatus.CANCELLED;

            case PLANNED ->
                target == ReleaseStatus.IN_PROGRESS ||
                        target == ReleaseStatus.CANCELLED;

            case IN_PROGRESS ->
                target == ReleaseStatus.RELEASED ||
                        target == ReleaseStatus.CANCELLED;

            case RELEASED, CANCELLED -> false;
        };

        if (!allowed) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Invalid release status transition: "
                            + current + " -> " + target);
        }
    }

    // ==========================================
    // SHARED UPDATE PERSISTENCE
    // ==========================================

    private ProjectReleaseResponse saveUpdatedRelease(
            ProjectRelease release) {

        try {

            ProjectRelease saved = releaseRepository.saveAndFlush(release);

            return toResponse(saved);

        } catch (
                OptimisticLockingFailureException | OptimisticLockException exception) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Release was modified concurrently",
                    exception);

        } catch (DataIntegrityViolationException exception) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Release conflicts with a database constraint",
                    exception);
        }
    }

    // ==========================================
    // REQUIRE RELEASE WITH PROJECT ISOLATION
    // ==========================================

    private ProjectRelease requireRelease(
            Long projectId,
            Long releaseId) {

        if (releaseId == null || releaseId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Release not found");
        }

        return releaseRepository
                .findByIdAndProject_Id(
                        releaseId,
                        projectId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Release not found"));
    }

    // ==========================================
    // OPTIMISTIC LOCKING VALIDATION
    // ==========================================

    private void validateExpectedVersion(
            Long expectedVersion) {

        if (expectedVersion == null ||
                expectedVersion < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Expected version must be zero or greater");
        }
    }

    private void requireMatchingVersion(
            ProjectRelease release,
            Long expectedVersion) {

        if (!Objects.equals(
                release.getVersion(),
                expectedVersion)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Release was modified by another transaction");
        }
    }

    // ==========================================
    // PAGINATION VALIDATION
    // ==========================================

    private void validatePagination(
            int page,
            int size) {

        if (page < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page number cannot be negative");
        }

        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page size must be between 1 and 100");
        }
    }

    // ==========================================
    // REQUIRE ACTIVE USER
    // ==========================================

    private AppUser requireActiveUser(
            Long authenticatedUserId) {

        if (authenticatedUserId == null ||
                authenticatedUserId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required");
        }

        AppUser actor = userRepository
                .findById(authenticatedUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authenticated user not found"));

        if (!actor.isEnabled()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "User account is disabled");
        }

        return actor;
    }

    // ==========================================
    // REQUIRE PROJECT
    // ==========================================

    private Project requireProject(
            Long projectId) {

        if (projectId == null ||
                projectId <= 0) {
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
    // PROJECT ACCESS
    // ==========================================

    private void requireProjectAccess(
            Long projectId,
            AppUser actor) {

        if (actor.getRole() == Role.ADMIN) {
            return;
        }

        boolean activeMember = projectMemberRepository
                .existsByProject_IdAndUser_IdAndActiveTrue(
                        projectId,
                        actor.getId());

        if (!activeMember) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Project not found");
        }
    }

    // ==========================================
    // RELEASE MANAGER PERMISSIONS
    // ==========================================

    private void requireReleaseManager(
            AppUser actor) {

        if (actor.getRole() != Role.ADMIN &&
                actor.getRole() != Role.PROJECT_MANAGER) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only project managers or administrators can manage releases");
        }
    }

    // ==========================================
    // ARCHIVED PROJECT PROTECTION
    // ==========================================

    private void requireEditableProject(
            Project project) {

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot modify releases in an archived project");
        }
    }

    // ==========================================
    // REQUIRED TEXT NORMALIZATION
    // ==========================================

    private String normalizeRequired(
            String value,
            String fieldName,
            int maxLength) {

        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    fieldName + " is required");
        }

        String normalized = value.strip();

        if (normalized.isEmpty() ||
                normalized.length() > maxLength) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    fieldName + " must contain between 1 and "
                            + maxLength + " characters");
        }

        return normalized;
    }

    // ==========================================
    // OPTIONAL DESCRIPTION
    // ==========================================

    private String normalizeDescription(
            String description) {

        if (description == null) {
            return null;
        }

        String normalized = description.strip();

        if (normalized.isEmpty()) {
            return null;
        }

        if (normalized.length() > MAX_DESCRIPTION_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Release description cannot exceed 10000 characters");
        }

        return normalized;
    }

    // ==========================================
    // ENTITY TO API RESPONSE
    // ==========================================

    private ProjectReleaseResponse toResponse(
            ProjectRelease release) {

        Project project = release.getProject();
        AppUser creator = release.getCreatedBy();

        return new ProjectReleaseResponse(
                release.getId(),
                project.getId(),
                release.getName(),
                release.getVersionLabel(),
                release.getDescription(),
                release.getStatus(),
                release.getPlannedReleaseAt(),
                release.getReleasedAt(),
                creator.getId(),
                creator.getFullName(),
                release.getCreatedAt(),
                release.getUpdatedAt(),
                release.getVersion());
    }
}
