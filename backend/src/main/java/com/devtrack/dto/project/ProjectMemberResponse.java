
package com.devtrack.dto.project;

import com.devtrack.enums.ProjectMemberRole;

import java.time.OffsetDateTime;

public record ProjectMemberResponse(

        Long membershipId,

        Long projectId,

        String projectKey,

        Long userId,

        String fullName,

        String email,

        ProjectMemberRole memberRole,

        boolean active,

        OffsetDateTime joinedAt

) {
}
