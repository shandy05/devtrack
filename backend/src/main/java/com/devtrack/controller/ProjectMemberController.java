
package com.devtrack.controller;

import com.devtrack.dto.project.AddProjectMemberRequest;
import com.devtrack.dto.project.ProjectMemberResponse;
import com.devtrack.service.ProjectMemberService;

import jakarta.validation.Valid;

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
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/projects/{projectId}/members")
public class ProjectMemberController {

    private final ProjectMemberService projectMemberService;

    public ProjectMemberController(
            ProjectMemberService projectMemberService) {
        this.projectMemberService = projectMemberService;
    }

    // ==========================================
    // ADD OR REACTIVATE PROJECT MEMBER
    // POST /api/projects/{projectId}/members
    // ==========================================

    @PostMapping
    public ResponseEntity<ProjectMemberResponse> addMember(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody AddProjectMemberRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        Long userId = getUserId(jwt);

        ProjectMemberResponse response = projectMemberService.addMember(
                projectId,
                request,
                userId);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // ==========================================
    // LIST ACTIVE PROJECT MEMBERS
    // GET /api/projects/{projectId}/members
    // ==========================================

    @GetMapping
    public ResponseEntity<List<ProjectMemberResponse>> getProjectMembers(
            @PathVariable("projectId") Long projectId,
            @AuthenticationPrincipal Jwt jwt) {

        Long userId = getUserId(jwt);

        List<ProjectMemberResponse> members = projectMemberService.getProjectMembers(
                projectId,
                userId);

        return ResponseEntity.ok(members);
    }

    // ==========================================
    // DEACTIVATE PROJECT MEMBER
    // DELETE /api/projects/{projectId}/members/{membershipId}
    // ==========================================

    @DeleteMapping("/{membershipId}")
    public ResponseEntity<Void> deactivateMember(
            @PathVariable("projectId") Long projectId,
            @PathVariable("membershipId") Long membershipId,
            @AuthenticationPrincipal Jwt jwt) {

        Long authenticatedUserId = getUserId(jwt);

        projectMemberService.deactivateMember(
                projectId,
                membershipId,
                authenticatedUserId);

        return ResponseEntity.noContent().build();
    }

    // ==========================================
    // EXTRACT AUTHENTICATED USER ID
    // ==========================================

    private Long getUserId(Jwt jwt) {

        if (jwt == null || jwt.getSubject() == null) {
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
