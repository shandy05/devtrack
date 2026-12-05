
package com.devtrack.service;

import com.devtrack.dto.dashboard.DashboardStatsResponse;
import com.devtrack.entity.AppUser;
import com.devtrack.entity.Project;
import com.devtrack.enums.DefectStatus;
import com.devtrack.enums.Role;
import com.devtrack.repository.DefectRepository;
import com.devtrack.repository.ProjectReleaseRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class DashboardService {

    private static final Set<DefectStatus> TERMINAL_STATUSES = EnumSet.of(
            DefectStatus.CLOSED,
            DefectStatus.REJECTED);

    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final DefectRepository defectRepository;
    private final ProjectReleaseRepository releaseRepository;

    public DashboardService(
            UserRepository userRepository,
            ProjectRepository projectRepository,
            DefectRepository defectRepository,
            ProjectReleaseRepository releaseRepository) {

        this.userRepository = userRepository;
        this.projectRepository = projectRepository;
        this.defectRepository = defectRepository;
        this.releaseRepository = releaseRepository;
    }

    // ==========================================
    // GET DASHBOARD STATISTICS
    // ==========================================

    @Transactional(readOnly = true)
    public DashboardStatsResponse getStats(
            Long authenticatedUserId) {

        if (authenticatedUserId == null
                || authenticatedUserId <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required");
        }

        AppUser user = userRepository
                .findById(authenticatedUserId)
                .filter(AppUser::isEnabled)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Invalid or inactive account"));

        // Only the administrator may see all projects.
        // All other roles use existing project visibility rules.

        List<Project> accessibleProjects = user.getRole() == Role.ADMIN
                ? projectRepository
                        .findAllByOrderByCreatedAtDesc()
                : projectRepository
                        .findAccessibleProjects(
                                authenticatedUserId);

        long totalDefects = 0;
        long openDefects = 0;
        long totalReleases = 0;
        long assignedToMe = 0;

        Map<String, Long> defectsByStatus = new LinkedHashMap<>();

        for (DefectStatus status : DefectStatus.values()) {
            defectsByStatus.put(status.name(), 0L);
        }

        List<DashboardStatsResponse.ProjectSummary> summaries = new ArrayList<>();

        // ==========================================
        // AGGREGATE ACCESSIBLE PROJECTS
        // ==========================================

        for (Project project : accessibleProjects) {

            Long projectId = project.getId();

            long projectDefects = defectRepository.countByProject_Id(
                    projectId);

            long projectOpenDefects = 0;

            // Defect status distribution.

            for (DefectStatus status : DefectStatus.values()) {

                long count = defectRepository
                        .countByProject_IdAndStatus(
                                projectId,
                                status);

                defectsByStatus.merge(
                        status.name(),
                        count,
                        Long::sum);

                if (!TERMINAL_STATUSES.contains(status)) {
                    projectOpenDefects += count;
                }
            }

            // Existing release repository supports
            // paginated queries. A one-row page provides
            // totalElements without fetching all releases.

            long projectReleases = releaseRepository
                    .findByProject_IdOrderByCreatedAtDescIdDesc(
                            projectId,
                            PageRequest.of(0, 1))
                    .getTotalElements();

            // Count defects assigned to the current user
            // inside accessible projects only.

            long projectAssignedToMe = defectRepository
                    .findByProject_IdAndAssignedTo_Id(
                            projectId,
                            authenticatedUserId,
                            PageRequest.of(0, 1))
                    .getTotalElements();

            totalDefects += projectDefects;
            openDefects += projectOpenDefects;
            totalReleases += projectReleases;
            assignedToMe += projectAssignedToMe;

            summaries.add(
                    new DashboardStatsResponse.ProjectSummary(
                            projectId,
                            project.getProjectKey(),
                            project.getName(),
                            project.getStatus().name(),
                            projectDefects,
                            projectOpenDefects,
                            projectReleases));
        }

        return new DashboardStatsResponse(
                accessibleProjects.size(),
                totalDefects,
                openDefects,
                totalReleases,
                assignedToMe,
                defectsByStatus,
                summaries);
    }
}
