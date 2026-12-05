
package com.devtrack.dto.release;

import com.devtrack.enums.ReleaseStatus;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.OffsetDateTime;

public record ChangeReleaseStatusRequest(

        // ==========================================
        // TARGET RELEASE STATUS
        // ==========================================

        @NotNull(message = "Release status is required") ReleaseStatus status,

        // ==========================================
        // EXPECTED DATABASE VERSION
        // ==========================================

        @NotNull(message = "Expected version is required") @PositiveOrZero(message = "Expected version must be zero or greater") Long expectedVersion,

        // ==========================================
        // OPTIONAL PLANNED RELEASE TIMESTAMP
        // ==========================================
        //
        // Used when scheduling a release.
        // The service will validate whether
        // it applies to the requested transition.

        OffsetDateTime plannedReleaseAt

) {
}
