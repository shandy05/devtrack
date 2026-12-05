
package com.devtrack.dto.defect;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public record AssignDefectRequest(

        // ==========================================
        // DEVELOPER TO ASSIGN
        // ==========================================

        @NotNull(message = "Assignee ID is required") @Positive(message = "Assignee ID must be positive") Long assigneeId,

        // ==========================================
        // OPTIMISTIC LOCKING
        // ==========================================

        @NotNull(message = "Expected version is required") @PositiveOrZero(message = "Expected version cannot be negative") Long expectedVersion

) {
}
