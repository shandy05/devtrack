
package com.devtrack.dto.project;

import com.devtrack.enums.ProjectMemberRole;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AddProjectMemberRequest(

        @NotNull(message = "User ID is required") @Positive(message = "User ID must be positive") Long userId,

        @NotNull(message = "Project member role is required") ProjectMemberRole memberRole

) {
}
