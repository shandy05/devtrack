
package com.devtrack.dto.comment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateDefectCommentRequest(

        @NotBlank(message = "Comment body is required") @Size(max = 5000, message = "Comment cannot exceed 5000 characters") String body

) {
}
