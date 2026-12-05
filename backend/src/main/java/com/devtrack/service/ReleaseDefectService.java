
package com.devtrack.service;

import com.devtrack.dto.release.LinkDefectToReleaseRequest;
import com.devtrack.dto.release.ReleaseDefectResponse;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Defect;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectRelease;
import com.devtrack.entity.ReleaseDefect;

import com.devtrack.enums.ProjectStatus;
import com.devtrack.enums.ReleaseStatus;
import com.devtrack.enums.Role;

import com.devtrack.repository.DefectRepository;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectReleaseRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.ReleaseDefectRepository;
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

import java.util.Objects;

@Service
public class ReleaseDefectService {

    private static final int MAX_PAGE_SIZE = 100;

    private final ReleaseDefectRepository releaseDefectRepository;
    private final ProjectReleaseRepository releaseRepository;
    private final DefectRepository defectRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;

    public ReleaseDefectService(
            ReleaseDefectRepository releaseDefectRepository,
            ProjectReleaseRepository releaseRepository,
            DefectRepository defectRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository) {
        this.releaseDefectRepository = releaseDefectRepository;
        this.releaseRepository = releaseRepository;
        this.defectRepository = defectRepository;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
    }

    // ==========================================
    // LINK DEFECT
    // ==========================================

    @Transactional
    public ReleaseDefectResponse linkDefect(
            Long projectId,
            Long releaseId,
            LinkDefectToReleaseRequest request,
            Long authenticatedUserId) {

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        Project project = requireProject(projectId);

        requireProjectAccess(projectId, actor);
        requireReleaseManager(actor);
        requireEditableProject(project);

        if (request == null ||
                request.defectId() == null ||
                request.defectId() <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A valid defect ID is required");
        }

        ProjectRelease release = requireRelease(
                projectId,
                releaseId);

        requireEditableRelease(release);

        Defect defect = requireDefect(
                projectId,
                request.defectId());

        if (releaseDefectRepository
                .existsByRelease_IdAndDefect_Id(
                        releaseId,
                        defect.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Defect is already linked to this release");
        }

        ReleaseDefect association = new ReleaseDefect();

        association.setRelease(release);
        association.setDefect(defect);
        association.setLinkedBy(actor);

        try {

            ReleaseDefect saved = releaseDefectRepository
                    .saveAndFlush(association);

            return toResponse(saved);

        } catch (DataIntegrityViolationException exception) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Defect association violates a database constraint",
                    exception);
        }
    }

    // ==========================================
    // LIST LINKED DEFECTS
    // ==========================================

    @Transactional(readOnly = true)
    public Page<ReleaseDefectResponse> getReleaseDefects(
            Long projectId,
            Long releaseId,
            int page,
            int size,
            Long authenticatedUserId) {

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        requireProject(projectId);
        requireProjectAccess(projectId, actor);
        requireRelease(projectId, releaseId);

        validatePagination(page, size);

        Page<ReleaseDefect> associations = releaseDefectRepository
                .findByRelease_IdOrderByLinkedAtDescIdDesc(
                        releaseId,
                        PageRequest.of(page, size));

        return associations.map(this::toResponse);
    }

    // ==========================================
    // UNLINK DEFECT
    // ==========================================

    @Transactional
    public void unlinkDefect(
            Long projectId,
            Long releaseId,
            Long defectId,
            Long authenticatedUserId) {

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        Project project = requireProject(projectId);

        requireProjectAccess(projectId, actor);
        requireReleaseManager(actor);
        requireEditableProject(project);

        ProjectRelease release = requireRelease(
                projectId,
                releaseId);

        requireEditableRelease(release);

        Defect defect = requireDefect(
                projectId,
                defectId);

        ReleaseDefect association = releaseDefectRepository
                .findByRelease_IdAndDefect_Id(
                        releaseId,
                        defect.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Defect is not linked to this release"));

        try {

            // JPA delete + explicit SQL flush.
            // The V7 database trigger checks the
            // release status while holding a row lock.

            releaseDefectRepository.delete(association);
            releaseDefectRepository.flush();

        } catch (
                OptimisticLockingFailureException | OptimisticLockException exception) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Defect association changed concurrently",
                    exception);

        } catch (DataIntegrityViolationException exception) {

            // NEW: maps V7 trigger constraint failures
            // to a client-visible HTTP 409 response.

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Defect association cannot be modified in its current state",
                    exception);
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
    // REQUIRE PROJECT ACCESS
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
    // RELEASE MANAGEMENT PERMISSIONS
    // ==========================================

    private void requireReleaseManager(AppUser actor) {

        if (actor.getRole() != Role.ADMIN &&
                actor.getRole() != Role.PROJECT_MANAGER) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only project managers or administrators can manage release defects");
        }
    }

    // ==========================================
    // PROJECT EDITABILITY
    // ==========================================

    private void requireEditableProject(Project project) {

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot modify releases in an archived project");
        }
    }

    // ==========================================
    // REQUIRE RELEASE IN REQUESTED PROJECT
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
    // RELEASE STATUS VALIDATION
    // ==========================================

    private void requireEditableRelease(
            ProjectRelease release) {

        ReleaseStatus status = release.getStatus();

        if (status == ReleaseStatus.RELEASED ||
                status == ReleaseStatus.CANCELLED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot modify defects in a released or cancelled release");
        }
    }

    // ==========================================
    // DEFECT PROJECT ISOLATION
    // ==========================================

    private Defect requireDefect(
            Long projectId,
            Long defectId) {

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
                !Objects.equals(
                        defect.getProject().getId(),
                        projectId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Defect not found");
        }

        return defect;
    }

    // ==========================================
    // PAGINATION
    // ==========================================

    private void validatePagination(int page, int size) {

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
    // RESPONSE MAPPING
    // ==========================================

    private ReleaseDefectResponse toResponse(
            ReleaseDefect association) {

        AppUser linkedBy = association.getLinkedBy();

        return new ReleaseDefectResponse(
                association.getId(),
                association.getRelease().getId(),
                association.getDefect().getId(),
                linkedBy.getId(),
                linkedBy.getFullName(),
                association.getLinkedAt());
    }
}
