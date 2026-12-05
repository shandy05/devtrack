
package com.devtrack.dto.release;

import com.devtrack.enums.ReleaseStatus;

import java.time.OffsetDateTime;

public record ProjectReleaseResponse(

        // ==========================================
        // RELEASE IDENTIFIER
        // ==========================================

        Long id,

        // ==========================================
        // PROJECT IDENTIFIER
        // ==========================================

        Long projectId,

        // ==========================================
        // RELEASE INFORMATION
        // ==========================================

        String name,

        String versionLabel,

        String description,

        // ==========================================
        // RELEASE LIFECYCLE
        // ==========================================

        ReleaseStatus status,

        // ==========================================
        // RELEASE SCHEDULE
        // ==========================================

        OffsetDateTime plannedReleaseAt,

        OffsetDateTime releasedAt,

        // ==========================================
        // CREATOR INFORMATION
        // ==========================================

        Long createdById,

        String createdByName,

        // ==========================================
        // AUDIT TIMESTAMPS
        // ==========================================

        OffsetDateTime createdAt,

        OffsetDateTime updatedAt,

        // ==========================================
        // OPTIMISTIC LOCKING VERSION
        // ==========================================

        Long version

) {
}
