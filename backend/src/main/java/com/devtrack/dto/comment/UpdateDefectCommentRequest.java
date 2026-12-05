
package com.devtrack.dto.comment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record UpdateDefectCommentRequest(

        @NotBlank(message = "Comment body is required") @Size(max = 5000, message = "Comment cannot exceed 5000 characters") String body,

        @NotNull(message = "Expected version is required") @PositiveOrZero(message = "Expected version must be zero or greater") Long expectedVersion

) {
}
