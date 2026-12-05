
package com.devtrack.dto.comment;

import java.time.OffsetDateTime;

public record DefectCommentResponse(

        // ==========================================
        // COMMENT IDENTIFIERS
        // ==========================================

        Long id,

        Long defectId,

        // ==========================================
        // COMMENT AUTHOR
        // ==========================================

        Long authorId,

        String authorName,

        // ==========================================
        // COMMENT CONTENT
        // ==========================================

        String body,

        // ==========================================
        // TIMESTAMPS
        // ==========================================

        OffsetDateTime createdAt,

        OffsetDateTime updatedAt,

        OffsetDateTime editedAt,

        OffsetDateTime deletedAt,

        // ==========================================
        // OPTIMISTIC LOCKING
        // ==========================================

        Long version

) {
}
