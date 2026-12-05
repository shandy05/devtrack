
package com.devtrack.dto.release;

import java.time.OffsetDateTime;

public record ReleaseDefectResponse(

        Long id,

        Long releaseId,

        Long defectId,

        Long linkedById,

        String linkedByName,

        OffsetDateTime linkedAt

) {
}
