
package com.devtrack.service;

import com.devtrack.dto.comment.CreateDefectCommentRequest;
import com.devtrack.dto.comment.DefectCommentResponse;
import com.devtrack.dto.comment.UpdateDefectCommentRequest;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Defect;
import com.devtrack.entity.DefectComment;
import com.devtrack.entity.Project;

import com.devtrack.enums.ProjectStatus;
import com.devtrack.enums.Role;

import com.devtrack.repository.DefectCommentRepository;
import com.devtrack.repository.DefectRepository;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;

import jakarta.persistence.OptimisticLockException;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Service
public class DefectCommentService {

    private static final int MAX_COMMENT_LENGTH = 5000;
    private static final int MAX_PAGE_SIZE = 100;

    private final DefectCommentRepository commentRepository;
    private final DefectRepository defectRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;

    // ==========================================
    // CONSTRUCTOR
    // ==========================================

    public DefectCommentService(
            DefectCommentRepository commentRepository,
            DefectRepository defectRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository) {
        this.commentRepository = commentRepository;
        this.defectRepository = defectRepository;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
    }

    // ==========================================
    // CREATE DEFECT COMMENT
    // ==========================================

    @Transactional
    public DefectCommentResponse createComment(
            Long projectId,
            Long defectId,
            CreateDefectCommentRequest request,
            Long authenticatedUserId) {

        AppUser author = requireActiveUser(
                authenticatedUserId);

        Project project = requireProject(projectId);

        requireProjectAccess(projectId, author);
        requireEditableProject(project);

        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Comment request is required");
        }

        String normalizedBody = normalizeBody(
                request.body());

        Defect defect = requireDefect(
                projectId,
                defectId);

        DefectComment comment = new DefectComment();

        comment.setDefect(defect);
        comment.setAuthor(author);
        comment.setBody(normalizedBody);

        comment.setEditedAt(null);
        comment.setDeletedAt(null);

        DefectComment savedComment = commentRepository.saveAndFlush(comment);

        return toResponse(savedComment);
    }

    // ==========================================
    // LIST ACTIVE DEFECT COMMENTS
    // ==========================================

    @Transactional(readOnly = true)
    public Page<DefectCommentResponse> getDefectComments(
            Long projectId,
            Long defectId,
            int page,
            int size,
            Long authenticatedUserId) {

        AppUser user = requireActiveUser(
                authenticatedUserId);

        requireProject(projectId);
        requireProjectAccess(projectId, user);

        if (page < 0 ||
                size < 1 ||
                size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page must be non-negative and size must be between 1 and 100");
        }

        requireDefect(projectId, defectId);

        Pageable pageable = PageRequest.of(
                page,
                size);

        Page<DefectComment> comments = commentRepository
                .findByDefect_IdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(
                        defectId,
                        pageable);

        return comments.map(this::toResponse);
    }

    // ==========================================
    // UPDATE DEFECT COMMENT
    // ==========================================

    @Transactional
    public DefectCommentResponse updateComment(
            Long projectId,
            Long defectId,
            Long commentId,
            UpdateDefectCommentRequest request,
            Long authenticatedUserId) {

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        Project project = requireProject(projectId);

        requireProjectAccess(projectId, actor);
        requireEditableProject(project);

        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Comment update request is required");
        }

        String normalizedBody = normalizeBody(
                request.body());

        validateExpectedVersion(
                request.expectedVersion());

        requireDefect(projectId, defectId);

        DefectComment comment = requireActiveComment(
                defectId,
                commentId);

        requireCommentAuthor(comment, actor);

        requireMatchingVersion(
                comment,
                request.expectedVersion());

        comment.setBody(normalizedBody);

        comment.setEditedAt(
                OffsetDateTime.now(ZoneOffset.UTC));

        try {

            DefectComment savedComment = commentRepository.saveAndFlush(
                    comment);

            return toResponse(savedComment);

        } catch (
                OptimisticLockingFailureException | OptimisticLockException exception) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Comment was modified concurrently. Refresh and retry.",
                    exception);
        }
    }

    // ==========================================
    // SOFT DELETE DEFECT COMMENT
    // ==========================================

    @Transactional
    public void deleteComment(
            Long projectId,
            Long defectId,
            Long commentId,
            Long expectedVersion,
            Long authenticatedUserId) {

        // 1. Validate authenticated user.

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        // 2. Verify project existence.

        Project project = requireProject(projectId);

        // 3. Enforce active project membership.

        requireProjectAccess(projectId, actor);

        // 4. Archived projects are read-only.

        requireEditableProject(project);

        // 5. Validate expected version.

        validateExpectedVersion(expectedVersion);

        // 6. Verify defect ownership.

        requireDefect(projectId, defectId);

        // 7. Find only an active comment.

        DefectComment comment = requireActiveComment(
                defectId,
                commentId);

        // 8. Only the original author can delete.

        requireCommentAuthor(comment, actor);

        // 9. Reject stale client versions.

        requireMatchingVersion(
                comment,
                expectedVersion);

        // 10. Soft delete the comment.
        //
        // Do not call repository.delete().
        // Keep the row in PostgreSQL.

        comment.setDeletedAt(
                OffsetDateTime.now(ZoneOffset.UTC));

        // Hibernate @PreUpdate updates updatedAt.
        // Hibernate @Version increments version.

        try {

            commentRepository.saveAndFlush(comment);

        } catch (
                OptimisticLockingFailureException | OptimisticLockException exception) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Comment was modified concurrently. Refresh and retry.",
                    exception);
        }
    }

    // ==========================================
    // REQUIRE ACTIVE USER
    // ==========================================

    private AppUser requireActiveUser(
            Long authenticatedUserId) {

        if (authenticatedUserId == null ||
                authenticatedUserId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required");
        }

        AppUser user = userRepository
                .findById(authenticatedUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authenticated user not found"));

        if (!user.isEnabled()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "User account is disabled");
        }

        return user;
    }

    // ==========================================
    // REQUIRE PROJECT
    // ==========================================

    private Project requireProject(Long projectId) {

        if (projectId == null || projectId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Project not found");
        }

        return projectRepository
                .findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Project not found"));
    }

    // ==========================================
    // REQUIRE NON-ARCHIVED PROJECT
    // ==========================================

    private void requireEditableProject(
            Project project) {

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot modify comments in an archived project");
        }
    }

    // ==========================================
    // REQUIRE DEFECT
    // ==========================================

    private Defect requireDefect(
            Long projectId,
            Long defectId) {

        if (defectId == null || defectId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Defect not found");
        }

        Defect defect = defectRepository
                .findById(defectId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Defect not found"));

        if (defect.getProject() == null ||
                !projectId.equals(
                        defect.getProject().getId())) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Defect not found");
        }

        return defect;
    }

    // ==========================================
    // REQUIRE ACTIVE COMMENT
    // ==========================================

    private DefectComment requireActiveComment(
            Long defectId,
            Long commentId) {

        if (commentId == null || commentId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Comment not found");
        }

        // Deleted comments are excluded
        // by the repository query.

        return commentRepository
                .findByIdAndDefect_IdAndDeletedAtIsNull(
                        commentId,
                        defectId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Comment not found"));
    }

    // ==========================================
    // REQUIRE PROJECT ACCESS
    // ==========================================

    private void requireProjectAccess(
            Long projectId,
            AppUser user) {

        if (user.getRole() == Role.ADMIN) {
            return;
        }

        boolean activeMember = projectMemberRepository
                .existsByProject_IdAndUser_IdAndActiveTrue(
                        projectId,
                        user.getId());

        if (!activeMember) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Project not found");
        }
    }

    // ==========================================
    // REQUIRE ORIGINAL COMMENT AUTHOR
    // ==========================================

    private void requireCommentAuthor(
            DefectComment comment,
            AppUser actor) {

        if (comment.getAuthor() == null ||
                !actor.getId().equals(
                        comment.getAuthor().getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the comment author can modify this comment");
        }
    }

    // ==========================================
    // VALIDATE EXPECTED VERSION
    // ==========================================

    private void validateExpectedVersion(
            Long expectedVersion) {

        if (expectedVersion == null ||
                expectedVersion < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Expected version must be zero or greater");
        }
    }

    // ==========================================
    // REQUIRE MATCHING VERSION
    // ==========================================

    private void requireMatchingVersion(
            DefectComment comment,
            Long expectedVersion) {

        if (!expectedVersion.equals(
                comment.getVersion())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Comment has been modified. Refresh and retry.");
        }
    }

    // ==========================================
    // NORMALIZE COMMENT BODY
    // ==========================================

    private String normalizeBody(String body) {

        if (body == null || body.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Comment body is required");
        }

        String normalized = body.strip();

        if (normalized.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Comment body cannot be empty");
        }

        if (normalized.length() > MAX_COMMENT_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Comment cannot exceed 5000 characters");
        }

        return normalized;
    }

    // ==========================================
    // MAP COMMENT TO API RESPONSE
    // ==========================================

    private DefectCommentResponse toResponse(
            DefectComment comment) {

        AppUser author = comment.getAuthor();
        Defect defect = comment.getDefect();

        return new DefectCommentResponse(

                comment.getId(),
                defect.getId(),

                author.getId(),
                author.getFullName(),

                comment.getBody(),

                comment.getCreatedAt(),
                comment.getUpdatedAt(),
                comment.getEditedAt(),
                comment.getDeletedAt(),

                comment.getVersion());
    }
}
