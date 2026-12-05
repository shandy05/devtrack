
package com.devtrack.dto.release;

import com.devtrack.enums.DefectPriority;
import com.devtrack.enums.DefectStatus;

import java.time.OffsetDateTime;

public record ReleaseBlockingDefectResponse(

        Long defectId,

        String title,

        DefectStatus status,

        DefectPriority priority,

        Long assignedToId,

        String assignedToName,

        OffsetDateTime linkedAt

) {
}
