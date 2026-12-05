
package com.devtrack.controller;

import com.devtrack.dto.comment.CreateDefectCommentRequest;
import com.devtrack.dto.comment.DefectCommentResponse;
import com.devtrack.dto.comment.UpdateDefectCommentRequest;

import com.devtrack.service.DefectCommentService;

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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/projects/{projectId}/defects/{defectId}/comments")
public class DefectCommentController {

    private final DefectCommentService commentService;

    public DefectCommentController(
            DefectCommentService commentService) {
        this.commentService = commentService;
    }

    // ==========================================
    // CREATE COMMENT
    // ==========================================

    @PostMapping
    public ResponseEntity<DefectCommentResponse> createComment(

            @PathVariable("projectId") Long projectId,

            @PathVariable("defectId") Long defectId,

            @Valid @RequestBody CreateDefectCommentRequest request,

            @AuthenticationPrincipal Jwt jwt) {

        Long authenticatedUserId = getUserId(jwt);

        DefectCommentResponse response = commentService.createComment(
                projectId,
                defectId,
                request,
                authenticatedUserId);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // ==========================================
    // LIST ACTIVE COMMENTS
    // ==========================================

    @GetMapping
    public ResponseEntity<Page<DefectCommentResponse>> getDefectComments(

            @PathVariable("projectId") Long projectId,

            @PathVariable("defectId") Long defectId,

            @RequestParam(defaultValue = "0") int page,

            @RequestParam(defaultValue = "10") int size,

            @AuthenticationPrincipal Jwt jwt) {

        Long authenticatedUserId = getUserId(jwt);

        Page<DefectCommentResponse> comments = commentService.getDefectComments(
                projectId,
                defectId,
                page,
                size,
                authenticatedUserId);

        return ResponseEntity.ok(comments);
    }

    // ==========================================
    // UPDATE COMMENT
    // ==========================================

    @PutMapping("/{commentId}")
    public ResponseEntity<DefectCommentResponse> updateComment(

            @PathVariable("projectId") Long projectId,

            @PathVariable("defectId") Long defectId,

            @PathVariable("commentId") Long commentId,

            @Valid @RequestBody UpdateDefectCommentRequest request,

            @AuthenticationPrincipal Jwt jwt) {

        Long authenticatedUserId = getUserId(jwt);

        DefectCommentResponse response = commentService.updateComment(
                projectId,
                defectId,
                commentId,
                request,
                authenticatedUserId);

        return ResponseEntity.ok(response);
    }

    // ==========================================
    // SOFT DELETE COMMENT
    // ==========================================

    @DeleteMapping("/{commentId}")
    public ResponseEntity<Void> deleteComment(

            @PathVariable("projectId") Long projectId,

            @PathVariable("defectId") Long defectId,

            @PathVariable("commentId") Long commentId,

            @RequestParam("expectedVersion") Long expectedVersion,

            @AuthenticationPrincipal Jwt jwt) {

        Long authenticatedUserId = getUserId(jwt);

        commentService.deleteComment(
                projectId,
                defectId,
                commentId,
                expectedVersion,
                authenticatedUserId);

        // HTTP 204 means deletion succeeded.
        // No response body is returned.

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
