
package com.devtrack.dto.defect;

import com.devtrack.enums.DefectPriority;
import com.devtrack.enums.DefectSeverity;
import com.devtrack.enums.DefectStatus;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record DefectResponse(

        // ==========================================
        // DEFECT IDENTITY
        // ==========================================

        Long id,

        Long projectId,

        String projectKey,

        // ==========================================
        // DEFECT INFORMATION
        // ==========================================

        String title,

        String description,

        String reproductionSteps,

        String expectedResult,

        String actualResult,

        String environment,

        // ==========================================
        // CLASSIFICATION
        // ==========================================

        DefectStatus status,

        DefectPriority priority,

        DefectSeverity severity,

        // ==========================================
        // REPORTER INFORMATION
        // ==========================================

        Long reportedById,

        String reportedByName,

        // ==========================================
        // ASSIGNEE INFORMATION
        // ==========================================

        Long assignedToId,

        String assignedToName,

        // ==========================================
        // DATES
        // ==========================================

        LocalDate dueDate,

        OffsetDateTime createdAt,

        OffsetDateTime updatedAt,

        OffsetDateTime resolvedAt,

        OffsetDateTime closedAt,

        // ==========================================
        // OPTIMISTIC LOCKING
        // ==========================================

        Long version

) {
}
