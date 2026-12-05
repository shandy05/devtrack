
package com.devtrack.dto.project;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record ProjectCreateRequest(

        @NotBlank(message = "Project key is required") @Pattern(regexp = "^[A-Za-z][A-Za-z0-9]{1,19}$", message = "Project key must contain 2 to 20 letters or numbers and start with a letter") String projectKey,

        @NotBlank(message = "Project name is required") @Size(min = 3, max = 150, message = "Project name must contain 3 to 150 characters") String name,

        @Size(max = 2000, message = "Description must not exceed 2000 characters") String description,

        LocalDate startDate,

        LocalDate targetEndDate

) {

    @AssertTrue(message = "Target end date cannot be earlier than start date")
    public boolean isDateRangeValid() {

        if (startDate == null || targetEndDate == null) {
            return true;
        }

        return !targetEndDate.isBefore(startDate);
    }
}
