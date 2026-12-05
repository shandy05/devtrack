
package com.devtrack.service;

import com.devtrack.dto.release.ReleaseReadinessResponse;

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
import com.devtrack.repository.ReleaseDefectRepository;
import com.devtrack.repository.UserRepository;

import org.springframework.http.HttpStatus;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.web.server.ResponseStatusException;

import java.util.Set;

@Service
public class ReleaseReadinessService {

    // ==========================================
    // RELEASE-READY DEFECT STATUSES
    // ==========================================

    private static final Set<DefectStatus> READY_STATUSES = Set.of(
            DefectStatus.VERIFIED,
            DefectStatus.CLOSED,
            DefectStatus.REJECTED);

    // ==========================================
    // REPOSITORIES
    // ==========================================

    private final ProjectReleaseRepository releaseRepository;

    private final ReleaseDefectRepository releaseDefectRepository;

    private final ProjectRepository projectRepository;

    private final ProjectMemberRepository projectMemberRepository;

    private final UserRepository userRepository;

    // ==========================================
    // CONSTRUCTOR
    // ==========================================

    public ReleaseReadinessService(
            ProjectReleaseRepository releaseRepository,
            ReleaseDefectRepository releaseDefectRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository) {

        this.releaseRepository = releaseRepository;

        this.releaseDefectRepository = releaseDefectRepository;

        this.projectRepository = projectRepository;

        this.projectMemberRepository = projectMemberRepository;

        this.userRepository = userRepository;
    }

    // ==========================================
    // GET RELEASE READINESS
    // ==========================================
    //
    // PostgreSQL REPEATABLE_READ provides a
    // consistent transaction snapshot for the
    // two separate count queries.
    //
    // This is a read-only report. It does not
    // reserve the release for finalization.
    // ==========================================

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ReleaseReadinessResponse getReleaseReadiness(
            Long projectId,
            Long releaseId,
            Long authenticatedUserId) {

        // ======================================
        // 1. VALIDATE AUTHENTICATED USER
        // ======================================

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        // ======================================
        // 2. VALIDATE PROJECT
        // ======================================

        Project project = requireProject(projectId);

        // ======================================
        // 3. VALIDATE PROJECT ACCESS
        // ======================================

        requireProjectAccess(
                projectId,
                actor);

        // ======================================
        // 4. VALIDATE RELEASE BELONGS TO PROJECT
        // ======================================

        ProjectRelease release = requireRelease(
                projectId,
                releaseId);

        // ======================================
        // 5. COUNT ALL LINKED DEFECTS
        // ======================================

        long totalLinkedDefects = releaseDefectRepository.countByRelease_Id(
                release.getId());

        // ======================================
        // 6. COUNT BLOCKING DEFECTS
        // ======================================
        //
        // Uses the existing readiness query
        // from ProjectReleaseRepository.
        //
        // READY: VERIFIED, CLOSED, REJECTED.
        // BLOCKING: every other status.
        // ======================================

        long blockingDefects = releaseRepository.countUnreadyDefects(
                release.getId(),
                READY_STATUSES);

        // ======================================
        // 7. DERIVE READY COUNT
        // ======================================

        long readyDefects = totalLinkedDefects - blockingDefects;

        // ======================================
        // 8. EVALUATE DEFECT QUALITY GATE
        // ======================================

        boolean qualityGatePassed = blockingDefects == 0;

        // ======================================
        // 9. CHECK RELEASE STATE
        // ======================================

        boolean inProgress = release.getStatus() == ReleaseStatus.IN_PROGRESS;

        // ======================================
        // 10. CHECK PROJECT STATE
        // ======================================

        boolean projectEditable = project.getStatus() != ProjectStatus.ARCHIVED;

        // ======================================
        // 11. CALCULATE ELIGIBILITY
        // ======================================

        boolean eligibleForFinalization = qualityGatePassed
                && inProgress
                && projectEditable;

        // ======================================
        // 12. RETURN READINESS REPORT
        // ======================================

        return new ReleaseReadinessResponse(
                projectId,
                release.getId(),
                release.getStatus(),
                totalLinkedDefects,
                readyDefects,
                blockingDefects,
                qualityGatePassed,
                eligibleForFinalization);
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
    // REQUIRE PROJECT ACCESS
    // ==========================================

    private void requireProjectAccess(
            Long projectId,
            AppUser actor) {

        // Administrators can inspect all projects.

        if (actor.getRole() == Role.ADMIN) {
            return;
        }

        // All other users must have an
        // active project membership.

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
    // REQUIRE RELEASE WITH PROJECT ISOLATION
    // ==========================================

    private ProjectRelease requireRelease(
            Long projectId,
            Long releaseId) {

        if (releaseId == null ||
                releaseId <= 0) {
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
}
