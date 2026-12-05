
package com.devtrack.controller;

import com.devtrack.dto.project.ProjectCreateRequest;
import com.devtrack.dto.project.ProjectResponse;
import com.devtrack.dto.project.ProjectUpdateRequest;
import com.devtrack.service.ProjectService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    // ==========================================
    // CREATE PROJECT
    // POST /api/projects
    // ==========================================

    @PostMapping
    public ResponseEntity<ProjectResponse> createProject(
            @Valid @RequestBody ProjectCreateRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        Long authenticatedUserId = getUserId(jwt);

        ProjectResponse response = projectService.createProject(
                request,
                authenticatedUserId);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // ==========================================
    // LIST ACCESSIBLE PROJECTS
    // GET /api/projects
    // ==========================================

    @GetMapping
    public ResponseEntity<List<ProjectResponse>> getMyProjects(
            @AuthenticationPrincipal Jwt jwt) {

        Long authenticatedUserId = getUserId(jwt);

        List<ProjectResponse> projects = projectService.getMyProjects(
                authenticatedUserId);

        return ResponseEntity.ok(projects);
    }

    // ==========================================
    // GET PROJECT BY ID
    // GET /api/projects/{projectId}
    // ==========================================

    @GetMapping("/{projectId}")
    public ResponseEntity<ProjectResponse> getProjectById(
            @PathVariable("projectId") Long projectId,
            @AuthenticationPrincipal Jwt jwt) {

        Long authenticatedUserId = getUserId(jwt);

        ProjectResponse response = projectService.getProjectById(
                projectId,
                authenticatedUserId);

        return ResponseEntity.ok(response);
    }

    // ==========================================
    // UPDATE PROJECT METADATA
    // PUT /api/projects/{projectId}
    // ==========================================

    @PutMapping("/{projectId}")
    public ResponseEntity<ProjectResponse> updateProject(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectUpdateRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        Long authenticatedUserId = getUserId(jwt);

        ProjectResponse response = projectService.updateProject(
                projectId,
                request,
                authenticatedUserId);

        return ResponseEntity.ok(response);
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
            return Long.valueOf(jwt.getSubject());

        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid authentication token");
        }
    }
}
