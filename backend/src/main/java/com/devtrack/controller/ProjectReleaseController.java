
package com.devtrack.controller;

import com.devtrack.dto.release.ChangeReleaseStatusRequest;
import com.devtrack.dto.release.CreateProjectReleaseRequest;
import com.devtrack.dto.release.ProjectReleaseResponse;
import com.devtrack.dto.release.UpdateProjectReleaseRequest;
import com.devtrack.service.ProjectReleaseService;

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
@RequestMapping("/api/projects/{projectId}/releases")
public class ProjectReleaseController {

    private final ProjectReleaseService releaseService;

    public ProjectReleaseController(
            ProjectReleaseService releaseService) {
        this.releaseService = releaseService;
    }

    // ==========================================
    // CREATE RELEASE
    // ==========================================

    @PostMapping
    public ResponseEntity<ProjectReleaseResponse> createRelease(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody CreateProjectReleaseRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        ProjectReleaseResponse response = releaseService.createRelease(
                projectId,
                request,
                getUserId(jwt));

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // ==========================================
    // LIST RELEASES
    // ==========================================

    @GetMapping
    public ResponseEntity<Page<ProjectReleaseResponse>> getProjectReleases(

            @PathVariable("projectId") Long projectId,

            @RequestParam(defaultValue = "0") int page,

            @RequestParam(defaultValue = "10") int size,

            @AuthenticationPrincipal Jwt jwt) {

        Page<ProjectReleaseResponse> releases = releaseService.getProjectReleases(
                projectId,
                page,
                size,
                getUserId(jwt));

        return ResponseEntity.ok(releases);
    }

    // ==========================================
    // GET RELEASE BY ID
    // ==========================================

    @GetMapping("/{releaseId}")
    public ResponseEntity<ProjectReleaseResponse> getReleaseById(
            @PathVariable("projectId") Long projectId,
            @PathVariable("releaseId") Long releaseId,
            @AuthenticationPrincipal Jwt jwt) {

        ProjectReleaseResponse release = releaseService.getReleaseById(
                projectId,
                releaseId,
                getUserId(jwt));

        return ResponseEntity.ok(release);
    }

    // ==========================================
    // UPDATE RELEASE METADATA
    // ==========================================

    @PutMapping("/{releaseId}")
    public ResponseEntity<ProjectReleaseResponse> updateRelease(
            @PathVariable("projectId") Long projectId,
            @PathVariable("releaseId") Long releaseId,
            @Valid @RequestBody UpdateProjectReleaseRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        ProjectReleaseResponse updated = releaseService.updateRelease(
                projectId,
                releaseId,
                request,
                getUserId(jwt));

        return ResponseEntity.ok(updated);
    }

    // ==========================================
    // CHANGE RELEASE STATUS - NEW
    // ==========================================

    @PatchMapping("/{releaseId}/status")
    public ResponseEntity<ProjectReleaseResponse> changeReleaseStatus(

            @PathVariable("projectId") Long projectId,

            @PathVariable("releaseId") Long releaseId,

            @Valid @RequestBody ChangeReleaseStatusRequest request,

            @AuthenticationPrincipal Jwt jwt) {

        ProjectReleaseResponse updated = releaseService.changeReleaseStatus(
                projectId,
                releaseId,
                request,
                getUserId(jwt));

        return ResponseEntity.ok(updated);
    }

    // ==========================================
    // EXTRACT USER ID FROM JWT
    // ==========================================

    private Long getUserId(Jwt jwt) {

        if (jwt == null || jwt.getSubject() == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required");
        }

        try {

            Long userId = Long.valueOf(jwt.getSubject());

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
