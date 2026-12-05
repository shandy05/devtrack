
package com.devtrack.service;

import com.devtrack.dto.release.ReleaseBlockingDefectResponse;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Project;

import com.devtrack.enums.DefectStatus;
import com.devtrack.enums.Role;

import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectReleaseRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.ReleaseBlockingDefectRepository;
import com.devtrack.repository.UserRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import org.springframework.http.HttpStatus;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.web.server.ResponseStatusException;

import java.util.Set;

@Service
public class ReleaseBlockingDefectService {

    // ==========================================
    // CONSTANTS
    // ==========================================

    private static final int MAX_PAGE_SIZE = 100;

    private static final Set<DefectStatus> READY_STATUSES = Set.of(
            DefectStatus.VERIFIED,
            DefectStatus.CLOSED,
            DefectStatus.REJECTED);

    // ==========================================
    // DEPENDENCIES
    // ==========================================

    private final ReleaseBlockingDefectRepository blockerRepository;

    private final ProjectReleaseRepository releaseRepository;

    private final ProjectRepository projectRepository;

    private final ProjectMemberRepository projectMemberRepository;

    private final UserRepository userRepository;

    // ==========================================
    // CONSTRUCTOR
    // ==========================================

    public ReleaseBlockingDefectService(
            ReleaseBlockingDefectRepository blockerRepository,
            ProjectReleaseRepository releaseRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository) {

        this.blockerRepository = blockerRepository;
        this.releaseRepository = releaseRepository;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
    }

    // ==========================================
    // GET PAGINATED RELEASE BLOCKERS
    // ==========================================

    @Transactional(readOnly = true)
    public Page<ReleaseBlockingDefectResponse> getBlockingDefects(
            Long projectId,
            Long releaseId,
            int page,
            int size,
            Long authenticatedUserId) {

        // 1. Authenticate and validate user.

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        // 2. Validate project.

        requireProject(projectId);

        // 3. Verify project membership.

        requireProjectAccess(projectId, actor);

        // 4. Validate release ID.

        if (releaseId == null ||
                releaseId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Release not found");
        }

        // 5. Require release within the project.

        if (releaseRepository
                .findByIdAndProject_Id(
                        releaseId,
                        projectId)
                .isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Release not found");
        }

        // 6. Validate pagination.

        validatePagination(page, size);

        // 7. Query only blocking defects.

        return blockerRepository.findBlockingDefects(
                releaseId,
                READY_STATUSES,
                PageRequest.of(page, size));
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
    // PROJECT ACCESS CONTROL
    // ==========================================

    private void requireProjectAccess(
            Long projectId,
            AppUser actor) {

        // Administrators can access all projects.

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

        if (size < 1 ||
                size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page size must be between 1 and 100");
        }
    }
}
