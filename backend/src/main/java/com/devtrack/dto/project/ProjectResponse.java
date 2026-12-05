
package com.devtrack.dto.project;

import com.devtrack.enums.ProjectStatus;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record ProjectResponse(

        Long id,

        String projectKey,

        String name,

        String description,

        ProjectStatus status,

        Long createdById,

        String createdByName,

        LocalDate startDate,

        LocalDate targetEndDate,

        OffsetDateTime createdAt,

        OffsetDateTime updatedAt

) {
}
