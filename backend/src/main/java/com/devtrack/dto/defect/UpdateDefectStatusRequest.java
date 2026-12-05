
package com.devtrack.dto.defect;

import com.devtrack.enums.DefectStatus;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record UpdateDefectStatusRequest(

        // ==========================================
        // REQUESTED DEFECT STATUS
        // ==========================================

        @NotNull(message = "Defect status is required") DefectStatus status,

        // ==========================================
        // OPTIMISTIC LOCKING VERSION
        // ==========================================

        @NotNull(message = "Expected version is required") @PositiveOrZero(message = "Expected version cannot be negative") Long expectedVersion

) {
}
