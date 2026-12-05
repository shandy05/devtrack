
package com.devtrack.dto.release;

import com.devtrack.enums.ReleaseStatus;

public record ReleaseReadinessResponse(

        Long projectId,

        Long releaseId,

        ReleaseStatus releaseStatus,

        long totalLinkedDefects,

        long readyDefects,

        long blockingDefects,

        boolean qualityGatePassed,

        boolean eligibleForFinalization

) {
}
