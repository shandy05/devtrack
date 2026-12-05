
package com.devtrack.controller;

import com.devtrack.dto.defect.AssignDefectRequest;
import com.devtrack.dto.defect.DefectCreateRequest;
import com.devtrack.dto.defect.DefectResponse;
import com.devtrack.dto.defect.UpdateDefectStatusRequest;

import com.devtrack.enums.DefectPriority;
import com.devtrack.enums.DefectSeverity;
import com.devtrack.enums.DefectStatus;

import com.devtrack.service.DefectService;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/projects/{projectId}/defects")
public class DefectController {

    private final DefectService defectService;

    public DefectController(
            DefectService defectService
    ) {
        this.defectService = defectService;
    }

    // ==========================================
    // CREATE DEFECT
    // POST /api/projects/{projectId}/defects
    // ==========================================

    @PostMapping
    public ResponseEntity<DefectResponse> createDefect(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody DefectCreateRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {

        Long authenticatedUserId = getUserId(jwt);

        DefectResponse response =
                defectService.createDefect(
                        projectId,
                        request,
                        authenticatedUserId
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // ==========================================
    // LIST AND FILTER PROJECT DEFECTS
    // GET /api/projects/{projectId}/defects
    // ==========================================

    @GetMapping
    public ResponseEntity<Page<DefectResponse>>
            getProjectDefects(

                    @PathVariable("projectId")
                    Long projectId,

                    @RequestParam(required = false)
                    DefectStatus status,

                    @RequestParam(required = false)
                    DefectPriority priority,

                    @RequestParam(required = false)
                    DefectSeverity severity,

                    @RequestParam(defaultValue = "0")
                    int page,

                    @RequestParam(defaultValue = "10")
                    int size,

                    @AuthenticationPrincipal Jwt jwt
            ) {

        Long authenticatedUserId = getUserId(jwt);

        Page<DefectResponse> defects =
                defectService.getProjectDefects(
                        projectId,
                        status,
                        priority,
                        severity,
                        page,
                        size,
                        authenticatedUserId
                );

        return ResponseEntity.ok(defects);
    }

    // ==========================================
    // ASSIGN DEFECT
    // PUT /api/projects/{projectId}/defects/{defectId}/assignee
    // ==========================================

    @PutMapping("/{defectId}/assignee")
    public ResponseEntity<DefectResponse> assignDefect(
            @PathVariable("projectId") Long projectId,
            @PathVariable("defectId") Long defectId,
            @Valid @RequestBody AssignDefectRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {

        Long authenticatedUserId = getUserId(jwt);

        DefectResponse response =
                defectService.assignDefect(
                        projectId,
                        defectId,
                        request,
                        authenticatedUserId
                );

        return ResponseEntity.ok(response);
    }

    // ==========================================
    // UPDATE DEFECT STATUS
    // PATCH /api/projects/{projectId}/defects/{defectId}/status
    // ==========================================

    @PatchMapping("/{defectId}/status")
    public ResponseEntity<DefectResponse> updateDefectStatus(
            @PathVariable("projectId") Long projectId,
            @PathVariable("defectId") Long defectId,
            @Valid @RequestBody UpdateDefectStatusRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {

        Long authenticatedUserId = getUserId(jwt);

        DefectResponse response =
                defectService.updateDefectStatus(
                        projectId,
                        defectId,
                        request,
                        authenticatedUserId
                );

        return ResponseEntity.ok(response);
    }

    // ==========================================
    // EXTRACT AUTHENTICATED USER ID
    // ==========================================

    private Long getUserId(Jwt jwt) {

        if (
                jwt == null ||
                jwt.getSubject() == null
        ) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required"
            );
        }

        try {

            Long userId = Long.valueOf(
                    jwt.getSubject()
            );

            if (userId <= 0) {
                throw new NumberFormatException(
                        "Invalid user ID"
                );
            }

            return userId;

        } catch (NumberFormatException exception) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid authentication token"
            );
        }
    }
}
