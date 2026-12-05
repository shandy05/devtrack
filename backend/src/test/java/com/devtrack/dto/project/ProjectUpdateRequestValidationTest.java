
package com.devtrack.dto.project;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class ProjectUpdateRequestValidationTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

    private static final Validator VALIDATOR = FACTORY.getValidator();

    @AfterAll
    static void closeValidatorFactory() {
        FACTORY.close();
    }

    @Test
    void validProjectUpdatePassesValidation() {
        ProjectUpdateRequest request = new ProjectUpdateRequest(
                "DevTrack Platform",
                "Updated project description",
                LocalDate.of(2027, 1, 1),
                LocalDate.of(2027, 6, 30));

        assertTrue(VALIDATOR.validate(request).isEmpty());
    }

    @Test
    void blankProjectNameIsRejected() {
        ProjectUpdateRequest request = new ProjectUpdateRequest(
                " ",
                null,
                null,
                null);

        assertTrue(
                VALIDATOR.validate(request).stream()
                        .anyMatch(violation -> violation.getPropertyPath()
                                .toString()
                                .equals("name")));
    }

    @Test
    void projectNameShorterThanThreeCharactersIsRejected() {
        ProjectUpdateRequest request = new ProjectUpdateRequest(
                "AB",
                null,
                null,
                null);

        assertFalse(VALIDATOR.validate(request).isEmpty());
    }

    @Test
    void projectNameLongerThan150CharactersIsRejected() {
        ProjectUpdateRequest request = new ProjectUpdateRequest(
                "A".repeat(151),
                null,
                null,
                null);

        assertFalse(VALIDATOR.validate(request).isEmpty());
    }

    @Test
    void descriptionLongerThan2000CharactersIsRejected() {
        ProjectUpdateRequest request = new ProjectUpdateRequest(
                "DevTrack Platform",
                "A".repeat(2001),
                null,
                null);

        assertTrue(
                VALIDATOR.validate(request).stream()
                        .anyMatch(violation -> violation.getPropertyPath()
                                .toString()
                                .equals("description")));
    }

    @Test
    void targetEndDateBeforeStartDateIsRejected() {
        ProjectUpdateRequest request = new ProjectUpdateRequest(
                "DevTrack Platform",
                null,
                LocalDate.of(2027, 6, 30),
                LocalDate.of(2027, 1, 1));

        assertTrue(
                VALIDATOR.validate(request).stream()
                        .anyMatch(violation -> violation.getMessage().contains(
                                "Target end date cannot be earlier")));
    }

    @Test
    void optionalDatesAreAllowed() {
        ProjectUpdateRequest withoutDates = new ProjectUpdateRequest(
                "DevTrack Platform",
                null,
                null,
                null);

        ProjectUpdateRequest startDateOnly = new ProjectUpdateRequest(
                "DevTrack Platform",
                null,
                LocalDate.of(2027, 1, 1),
                null);

        ProjectUpdateRequest targetDateOnly = new ProjectUpdateRequest(
                "DevTrack Platform",
                null,
                null,
                LocalDate.of(2027, 6, 30));

        assertTrue(VALIDATOR.validate(withoutDates).isEmpty());
        assertTrue(VALIDATOR.validate(startDateOnly).isEmpty());
        assertTrue(VALIDATOR.validate(targetDateOnly).isEmpty());
    }
}
