
package com.devtrack.dto.defect;

import com.devtrack.enums.DefectActivityType;
import com.devtrack.enums.DefectStatus;

import java.time.OffsetDateTime;

public record DefectActivityResponse(

        Long id,

        Long defectId,

        Long actorId,

        String actorName,

        DefectActivityType eventType,

        DefectStatus oldStatus,

        DefectStatus newStatus,

        Long oldAssigneeId,

        String oldAssigneeName,

        Long newAssigneeId,

        String newAssigneeName,

        OffsetDateTime occurredAt

) {
}
