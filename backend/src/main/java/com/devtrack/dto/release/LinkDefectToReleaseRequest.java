
package com.devtrack.dto.release;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record LinkDefectToReleaseRequest(

        @NotNull(message = "Defect ID is required") @Positive(message = "Defect ID must be positive") Long defectId

) {
}
