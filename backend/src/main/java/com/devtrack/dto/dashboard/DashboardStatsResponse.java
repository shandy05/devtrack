
package com.devtrack.dto.dashboard;

import java.util.List;
import java.util.Map;

public record DashboardStatsResponse(

        long totalProjects,

        long totalDefects,

        long openDefects,

        long totalReleases,

        long assignedToMe,

        Map<String, Long> defectsByStatus,

        List<ProjectSummary> projects

) {

    public record ProjectSummary(

            Long id,

            String projectKey,

            String name,

            String status,

            long totalDefects,

            long openDefects,

            long totalReleases

    ) {
    }
}
