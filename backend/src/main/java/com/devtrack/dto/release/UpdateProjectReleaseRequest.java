
package com.devtrack.dto.release;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public record UpdateProjectReleaseRequest(

        // ==========================================
        // RELEASE NAME
        // ==========================================

        @NotBlank(message = "Release name is required") @Size(max = 150, message = "Release name cannot exceed 150 characters") String name,

        // ==========================================
        // RELEASE VERSION LABEL
        // ==========================================

        @NotBlank(message = "Release version label is required") @Size(max = 64, message = "Version label cannot exceed 64 characters") String versionLabel,

        // ==========================================
        // OPTIONAL DESCRIPTION
        // ==========================================

        @Size(max = 10000, message = "Description cannot exceed 10000 characters") String description,

        // ==========================================
        // OPTIONAL PLANNED RELEASE DATE
        // ==========================================

        OffsetDateTime plannedReleaseAt,

        // ==========================================
        // OPTIMISTIC LOCKING
        // ==========================================

        @NotNull(message = "Expected version is required") @PositiveOrZero(message = "Expected version must be zero or greater") Long expectedVersion

) {
}
