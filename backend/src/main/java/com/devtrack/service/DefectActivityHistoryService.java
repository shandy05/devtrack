
package com.devtrack.service;

import com.devtrack.dto.defect.DefectActivityResponse;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Defect;
import com.devtrack.entity.DefectActivityHistory;
import com.devtrack.entity.Project;

import com.devtrack.enums.Role;

import com.devtrack.repository.DefectActivityHistoryRepository;
import com.devtrack.repository.DefectRepository;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DefectActivityHistoryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final DefectActivityHistoryRepository activityRepository;

    private final DefectRepository defectRepository;

    private final ProjectRepository projectRepository;

    private final ProjectMemberRepository projectMemberRepository;

    private final UserRepository userRepository;

    // ==========================================
    // CONSTRUCTOR
    // ==========================================

    public DefectActivityHistoryService(
            DefectActivityHistoryRepository activityRepository,
            DefectRepository defectRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository) {

        this.activityRepository = activityRepository;

        this.defectRepository = defectRepository;

        this.projectRepository = projectRepository;

        this.projectMemberRepository = projectMemberRepository;

        this.userRepository = userRepository;
    }

    // ==========================================
    // GET DEFECT ACTIVITY HISTORY
    // ==========================================

    @Transactional(readOnly = true)
    public Page<DefectActivityResponse> getDefectActivities(
            Long projectId,
            Long defectId,
            int page,
            int size,
            Long authenticatedUserId) {

        // 1. Validate authenticated user.

        AppUser user = requireActiveUser(
                authenticatedUserId);

        // 2. Verify project exists.

        requireProject(projectId);

        // 3. Verify access to project.

        requireProjectAccess(
                projectId,
                user);

        // 4. Validate pagination parameters.

        if (page < 0 ||
                size < 1 ||
                size > MAX_PAGE_SIZE) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page must be non-negative and size must be between 1 and 100");
        }

        // 5. Validate defect identifier.

        if (defectId == null || defectId <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Defect not found");
        }

        // 6. Find the defect.

        Defect defect = defectRepository
                .findById(defectId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Defect not found"));

        // 7. Enforce project isolation.

        if (defect.getProject() == null ||
                !projectId.equals(
                        defect.getProject().getId())) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Defect not found");
        }

        // 8. Retrieve activity history.

        Pageable pageable = PageRequest.of(
                page,
                size);

        Page<DefectActivityHistory> activities = activityRepository
                .findByDefect_IdOrderByOccurredAtDescIdDesc(
                        defectId,
                        pageable);

        // 9. Convert entities to API DTOs.

        return activities.map(this::toResponse);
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
    // VERIFY PROJECT MEMBERSHIP
    // ==========================================

    private void requireProjectAccess(
            Long projectId,
            AppUser user) {

        // Administrators may access all projects.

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
    // MAP ENTITY TO RESPONSE
    // ==========================================

    private DefectActivityResponse toResponse(
            DefectActivityHistory activity) {

        AppUser actor = activity.getActor();

        AppUser oldAssignee = activity.getOldAssignee();

        AppUser newAssignee = activity.getNewAssignee();

        return new DefectActivityResponse(

                activity.getId(),

                activity.getDefect().getId(),

                actor.getId(),

                actor.getFullName(),

                activity.getEventType(),

                activity.getOldStatus(),

                activity.getNewStatus(),

                oldAssignee != null
                        ? oldAssignee.getId()
                        : null,

                oldAssignee != null
                        ? oldAssignee.getFullName()
                        : null,

                newAssignee != null
                        ? newAssignee.getId()
                        : null,

                newAssignee != null
                        ? newAssignee.getFullName()
                        : null,

                activity.getOccurredAt());
    }
}
