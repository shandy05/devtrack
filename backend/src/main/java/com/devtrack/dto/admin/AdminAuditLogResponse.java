
package com.devtrack.dto.admin;

import com.devtrack.entity.AdminAuditLog.ActionType;

import java.time.OffsetDateTime;

public record AdminAuditLogResponse(
        Long id,
        Long actorUserId,
        String actorEmail,
        Long targetUserId,
        String targetEmail,
        ActionType actionType,
        String previousValue,
        String newValue,
        OffsetDateTime createdAt) {
}
