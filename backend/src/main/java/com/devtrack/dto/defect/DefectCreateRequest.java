
package com.devtrack.dto.defect;

import com.devtrack.enums.DefectPriority;
import com.devtrack.enums.DefectSeverity;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record DefectCreateRequest(

        // ==========================================
        // REQUIRED FIELDS
        // ==========================================

        @NotBlank(message = "Defect title is required") @Size(max = 200, message = "Title must not exceed 200 characters") String title,

        @NotBlank(message = "Defect description is required") @Size(max = 5000, message = "Description must not exceed 5000 characters") String description,

        // ==========================================
        // REPRODUCTION DETAILS
        // ==========================================

        @Size(max = 5000, message = "Reproduction steps must not exceed 5000 characters") String reproductionSteps,

        @Size(max = 2000, message = "Expected result must not exceed 2000 characters") String expectedResult,

        @Size(max = 2000, message = "Actual result must not exceed 2000 characters") String actualResult,

        @Size(max = 255, message = "Environment must not exceed 255 characters") String environment,

        // ==========================================
        // CLASSIFICATION
        // ==========================================

        DefectPriority priority,

        DefectSeverity severity,

        // ==========================================
        // OPTIONAL DEADLINE
        // ==========================================

        @FutureOrPresent(message = "Due date cannot be in the past") LocalDate dueDate

) {
}
