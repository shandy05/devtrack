
package com.devtrack.controller;

import com.devtrack.dto.release.LinkDefectToReleaseRequest;
import com.devtrack.dto.release.ReleaseDefectResponse;
import com.devtrack.service.ReleaseDefectService;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/projects/{projectId}/releases/{releaseId}/defects")
public class ReleaseDefectController {

    private final ReleaseDefectService releaseDefectService;

    public ReleaseDefectController(
            ReleaseDefectService releaseDefectService) {
        this.releaseDefectService = releaseDefectService;
    }

    // ==========================================
    // POST - LINK DEFECT TO RELEASE
    // ==========================================

    @PostMapping
    public ResponseEntity<ReleaseDefectResponse> linkDefect(

            @PathVariable("projectId") Long projectId,

            @PathVariable("releaseId") Long releaseId,

            @Valid @RequestBody LinkDefectToReleaseRequest request,

            @AuthenticationPrincipal Jwt jwt) {

        Long authenticatedUserId = getUserId(jwt);

        ReleaseDefectResponse response = releaseDefectService.linkDefect(
                projectId,
                releaseId,
                request,
                authenticatedUserId);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // ==========================================
    // GET - LIST LINKED DEFECTS
    // ==========================================

    @GetMapping
    public ResponseEntity<Page<ReleaseDefectResponse>> getReleaseDefects(

            @PathVariable("projectId") Long projectId,

            @PathVariable("releaseId") Long releaseId,

            @RequestParam(defaultValue = "0") int page,

            @RequestParam(defaultValue = "10") int size,

            @AuthenticationPrincipal Jwt jwt) {

        Long authenticatedUserId = getUserId(jwt);

        Page<ReleaseDefectResponse> response = releaseDefectService.getReleaseDefects(
                projectId,
                releaseId,
                page,
                size,
                authenticatedUserId);

        return ResponseEntity.ok(response);
    }

    // ==========================================
    // DELETE - UNLINK DEFECT FROM RELEASE
    // ==========================================

    @DeleteMapping("/{defectId}")
    public ResponseEntity<Void> unlinkDefect(

            @PathVariable("projectId") Long projectId,

            @PathVariable("releaseId") Long releaseId,

            @PathVariable("defectId") Long defectId,

            @AuthenticationPrincipal Jwt jwt) {

        Long authenticatedUserId = getUserId(jwt);

        releaseDefectService.unlinkDefect(
                projectId,
                releaseId,
                defectId,
                authenticatedUserId);

        return ResponseEntity.noContent().build();
    }

    // ==========================================
    // GET AUTHENTICATED USER ID FROM JWT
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
