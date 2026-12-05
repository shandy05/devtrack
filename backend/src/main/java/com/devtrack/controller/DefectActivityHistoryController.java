
package com.devtrack.controller;

import com.devtrack.dto.defect.DefectActivityResponse;

import com.devtrack.service.DefectActivityHistoryService;

import org.springframework.data.domain.Page;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/projects/{projectId}/defects/{defectId}/activities")
public class DefectActivityHistoryController {

    private final DefectActivityHistoryService activityService;

    // ==========================================
    // CONSTRUCTOR
    // ==========================================

    public DefectActivityHistoryController(
            DefectActivityHistoryService activityService) {
        this.activityService = activityService;
    }

    // ==========================================
    // GET DEFECT ACTIVITY HISTORY
    // ==========================================

    @GetMapping
    public ResponseEntity<Page<DefectActivityResponse>> getDefectActivities(

            @PathVariable("projectId") Long projectId,

            @PathVariable("defectId") Long defectId,

            @RequestParam(defaultValue = "0") int page,

            @RequestParam(defaultValue = "10") int size,

            @AuthenticationPrincipal Jwt jwt) {

        Long authenticatedUserId = getUserId(jwt);

        Page<DefectActivityResponse> activities = activityService.getDefectActivities(
                projectId,
                defectId,
                page,
                size,
                authenticatedUserId);

        return ResponseEntity.ok(activities);
    }

    // ==========================================
    // EXTRACT AUTHENTICATED USER ID
    // ==========================================

    private Long getUserId(Jwt jwt) {

        if (jwt == null ||
                jwt.getSubject() == null) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required");
        }

        try {

            Long userId = Long.valueOf(
                    jwt.getSubject());

            if (userId <= 0) {

                throw new NumberFormatException(
                        "Invalid user ID");
            }

            return userId;

        } catch (NumberFormatException exception) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid authentication token");
        }
    }
}
