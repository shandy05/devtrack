
package com.devtrack.controller;

import com.devtrack.dto.release.ReleaseBlockingDefectResponse;
import com.devtrack.service.ReleaseBlockingDefectService;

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
@RequestMapping("/api/projects/{projectId}/releases/{releaseId}/readiness/blockers")
public class ReleaseBlockingDefectController {

    private final ReleaseBlockingDefectService blockerService;

    // ==========================================
    // CONSTRUCTOR
    // ==========================================

    public ReleaseBlockingDefectController(
            ReleaseBlockingDefectService blockerService) {
        this.blockerService = blockerService;
    }

    // ==========================================
    // GET RELEASE BLOCKING DEFECTS
    // ==========================================

    @GetMapping
    public ResponseEntity<Page<ReleaseBlockingDefectResponse>> getBlockingDefects(

            @PathVariable("projectId") Long projectId,

            @PathVariable("releaseId") Long releaseId,

            @RequestParam(defaultValue = "0") int page,

            @RequestParam(defaultValue = "10") int size,

            @AuthenticationPrincipal Jwt jwt) {

        Long authenticatedUserId = getUserId(jwt);

        Page<ReleaseBlockingDefectResponse> result = blockerService.getBlockingDefects(
                projectId,
                releaseId,
                page,
                size,
                authenticatedUserId);

        return ResponseEntity.ok(result);
    }

    // ==========================================
    // GET USER ID FROM JWT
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
