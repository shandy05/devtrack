
package com.devtrack.controller;

import com.devtrack.dto.release.ReleaseReadinessResponse;

import com.devtrack.service.ReleaseReadinessService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/projects/{projectId}/releases/{releaseId}/readiness")
public class ReleaseReadinessController {

    private final ReleaseReadinessService readinessService;

    // ==========================================
    // CONSTRUCTOR
    // ==========================================

    public ReleaseReadinessController(
            ReleaseReadinessService readinessService) {
        this.readinessService = readinessService;
    }

    // ==========================================
    // GET RELEASE READINESS
    // ==========================================

    @GetMapping
    public ResponseEntity<ReleaseReadinessResponse> getReleaseReadiness(

            @PathVariable("projectId") Long projectId,

            @PathVariable("releaseId") Long releaseId,

            @AuthenticationPrincipal Jwt jwt) {

        Long authenticatedUserId = getUserId(jwt);

        ReleaseReadinessResponse response = readinessService.getReleaseReadiness(
                projectId,
                releaseId,
                authenticatedUserId);

        return ResponseEntity.ok(response);
    }

    // ==========================================
    // READ USER ID FROM JWT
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
