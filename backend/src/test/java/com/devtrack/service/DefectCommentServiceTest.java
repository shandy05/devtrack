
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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DefectCommentServiceTest {

    @Mock
    private DefectCommentRepository commentRepository;

    @Mock
    private DefectRepository defectRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private ProjectMemberRepository projectMemberRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private DefectCommentService commentService;

    private static final Long PROJECT_ID = 1L;
    private static final Long DEFECT_ID = 312L;
    private static final Long COMMENT_ID = 1L;
    private static final Long ACTOR_ID = 10L;

    private static final OffsetDateTime FIXED_TIME = OffsetDateTime.parse(
            "2026-12-02T14:51:08Z");

    // ==========================================
    // TEST DATA HELPERS
    // ==========================================

    private AppUser user(
            Long id,
            Role role) {

        AppUser result = new AppUser();

        ReflectionTestUtils.setField(
                result,
                "id",
                id);

        result.setFullName("Test User " + id);
        result.setEmail("user" + id + "@example.com");
        result.setRole(role);
        result.setEnabled(true);

        return result;
    }

    private Project project(
            Long id,
            ProjectStatus status) {

        Project result = new Project();

        ReflectionTestUtils.setField(
                result,
                "id",
                id);

        result.setProjectKey("DVT");
        result.setName("DevTrack Test Project");
        result.setStatus(status);

        return result;
    }

    private Defect defect(
            Long id,
            Project project) {

        Defect result = new Defect();

        ReflectionTestUtils.setField(
                result,
                "id",
                id);

        result.setProject(project);

        return result;
    }

    private DefectComment comment(
            Defect defect,
            AppUser author,
            Long version) {

        DefectComment result = new DefectComment();

        ReflectionTestUtils.setField(
                result,
                "id",
                COMMENT_ID);

        ReflectionTestUtils.setField(
                result,
                "version",
                version);

        ReflectionTestUtils.setField(
                result,
                "createdAt",
                FIXED_TIME);

        ReflectionTestUtils.setField(
                result,
                "updatedAt",
                FIXED_TIME);

        result.setDefect(defect);
        result.setAuthor(author);
        result.setBody("Original comment body");

        return result;
    }

    // ==========================================
    // AUTHORIZATION HELPERS
    // ==========================================

    private AppUser allowAccess(
            Role role,
            ProjectStatus status) {

        AppUser actor = user(
                ACTOR_ID,
                role);

        when(userRepository.findById(ACTOR_ID))
                .thenReturn(Optional.of(actor));

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(
                        Optional.of(
                                project(PROJECT_ID, status)));

        if (role != Role.ADMIN) {

            when(
                    projectMemberRepository
                            .existsByProject_IdAndUser_IdAndActiveTrue(
                                    PROJECT_ID,
                                    ACTOR_ID))
                    .thenReturn(true);
        }

        return actor;
    }

    private AppUser allowAccess() {

        return allowAccess(
                Role.DEVELOPER,
                ProjectStatus.ACTIVE);
    }

    private Defect allowDefect(
            Long owningProjectId) {

        Defect result = defect(
                DEFECT_ID,
                project(
                        owningProjectId,
                        ProjectStatus.ACTIVE));

        when(defectRepository.findById(DEFECT_ID))
                .thenReturn(Optional.of(result));

        return result;
    }

    private Defect allowDefect() {

        return allowDefect(PROJECT_ID);
    }

    private DefectComment allowComment(
            Defect defect,
            AppUser author,
            Long version) {

        DefectComment result = comment(
                defect,
                author,
                version);

        when(
                commentRepository
                        .findByIdAndDefect_IdAndDeletedAtIsNull(
                                COMMENT_ID,
                                DEFECT_ID))
                .thenReturn(Optional.of(result));

        return result;
    }

    // ==========================================
    // SERVICE INVOCATION HELPERS
    // ==========================================

    private DefectCommentResponse create(
            String body) {

        return commentService.createComment(
                PROJECT_ID,
                DEFECT_ID,
                new CreateDefectCommentRequest(body),
                ACTOR_ID);
    }

    private Page<DefectCommentResponse> list(
            int page,
            int size) {

        return commentService.getDefectComments(
                PROJECT_ID,
                DEFECT_ID,
                page,
                size,
                ACTOR_ID);
    }

    private DefectCommentResponse update(
            String body,
            Long expectedVersion) {

        return commentService.updateComment(
                PROJECT_ID,
                DEFECT_ID,
                COMMENT_ID,
                new UpdateDefectCommentRequest(
                        body,
                        expectedVersion),
                ACTOR_ID);
    }

    private void delete(
            Long expectedVersion) {

        commentService.deleteComment(
                PROJECT_ID,
                DEFECT_ID,
                COMMENT_ID,
                expectedVersion,
                ACTOR_ID);
    }

    private void assertHttpStatus(
            HttpStatus expectedStatus,
            Executable operation) {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                operation);

        assertEquals(
                expectedStatus,
                exception.getStatusCode());
    }

    // ==========================================
    // MOCK DATABASE GENERATED VALUES
    // ==========================================

    private void mockCreatedComment() {

        when(
                commentRepository.saveAndFlush(
                        any(DefectComment.class)))
                .thenAnswer(invocation -> {

                    DefectComment saved = invocation.getArgument(0);

                    ReflectionTestUtils.setField(
                            saved,
                            "id",
                            COMMENT_ID);

                    ReflectionTestUtils.setField(
                            saved,
                            "version",
                            0L);

                    ReflectionTestUtils.setField(
                            saved,
                            "createdAt",
                            FIXED_TIME);

                    ReflectionTestUtils.setField(
                            saved,
                            "updatedAt",
                            FIXED_TIME);

                    return saved;
                });
    }

    // ==========================================
    // 1. CREATE VALID COMMENT
    // ==========================================

    @Test
    void createCommentTrimsBodyAndSavesAuthor() {

        AppUser actor = allowAccess();
        allowDefect();
        mockCreatedComment();

        DefectCommentResponse result = create("  Investigating issue  ");

        assertEquals(COMMENT_ID, result.id());
        assertEquals(DEFECT_ID, result.defectId());
        assertEquals(actor.getId(), result.authorId());

        assertEquals(
                "Investigating issue",
                result.body());

        assertEquals(0L, result.version());

        assertEquals(FIXED_TIME, result.createdAt());
        assertEquals(FIXED_TIME, result.updatedAt());

        assertNull(result.editedAt());
        assertNull(result.deletedAt());

        verify(commentRepository)
                .saveAndFlush(
                        argThat(saved -> saved.getDefect().getId()
                                .equals(DEFECT_ID)
                                && saved.getAuthor().getId()
                                        .equals(ACTOR_ID)
                                && saved.getBody()
                                        .equals("Investigating issue")));
    }

    // ==========================================
    // 2. ADMIN CAN CREATE COMMENT
    // ==========================================

    @Test
    void administratorCanCreateWithoutMembership() {

        allowAccess(
                Role.ADMIN,
                ProjectStatus.ACTIVE);

        allowDefect();
        mockCreatedComment();

        DefectCommentResponse result = create("Administrator comment");

        assertEquals(
                "Administrator comment",
                result.body());

        verifyNoInteractions(projectMemberRepository);
    }

    // ==========================================
    // 3. NULL CREATE REQUEST
    // ==========================================

    @Test
    void nullCreateRequestReturns400() {

        allowAccess();

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> commentService.createComment(
                        PROJECT_ID,
                        DEFECT_ID,
                        null,
                        ACTOR_ID));

        verifyNoInteractions(commentRepository);
    }

    // ==========================================
    // 4. BLANK COMMENT BODY
    // ==========================================

    @Test
    void blankCommentBodyReturns400() {

        allowAccess();

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> create("   "));

        verifyNoInteractions(commentRepository);
    }

    // ==========================================
    // 5. COMMENT TOO LONG
    // ==========================================

    @Test
    void excessiveCommentLengthReturns400() {

        allowAccess();

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> create("a".repeat(5001)));

        verifyNoInteractions(commentRepository);
    }

    // ==========================================
    // 6. ARCHIVED PROJECT
    // ==========================================

    @Test
    void archivedProjectRejectsCommentCreation() {

        allowAccess(
                Role.DEVELOPER,
                ProjectStatus.ARCHIVED);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                () -> create("New comment"));

        verifyNoInteractions(commentRepository);
    }

    // ==========================================
    // 7. NON-MEMBER
    // ==========================================

    @Test
    void nonMemberCannotCreateComment() {

        AppUser actor = user(
                ACTOR_ID,
                Role.DEVELOPER);

        when(userRepository.findById(ACTOR_ID))
                .thenReturn(Optional.of(actor));

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(
                        Optional.of(
                                project(
                                        PROJECT_ID,
                                        ProjectStatus.ACTIVE)));

        // Membership lookup defaults to false.

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                () -> create("Unauthorized comment"));

        verifyNoInteractions(commentRepository);
        verifyNoInteractions(defectRepository);
    }

    // ==========================================
    // 8. DEFECT BELONGS TO ANOTHER PROJECT
    // ==========================================

    @Test
    void cannotCommentOnAnotherProjectsDefect() {

        allowAccess();
        allowDefect(999L);

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                () -> create("Wrong project"));

        verifyNoInteractions(commentRepository);
    }

    // ==========================================
    // 9. MISSING AUTHENTICATED USER
    // ==========================================

    @Test
    void missingAuthenticatedUserReturns401() {

        assertHttpStatus(
                HttpStatus.UNAUTHORIZED,
                () -> commentService.createComment(
                        PROJECT_ID,
                        DEFECT_ID,
                        new CreateDefectCommentRequest(
                                "Test"),
                        null));

        verifyNoInteractions(commentRepository);
        verifyNoInteractions(userRepository);
    }

    // ==========================================
    // 10. DISABLED AUTHENTICATED USER
    // ==========================================

    @Test
    void disabledUserCannotCreateComment() {

        AppUser actor = user(
                ACTOR_ID,
                Role.DEVELOPER);

        actor.setEnabled(false);

        when(userRepository.findById(ACTOR_ID))
                .thenReturn(Optional.of(actor));

        assertHttpStatus(
                HttpStatus.UNAUTHORIZED,
                () -> create("Test"));

        verifyNoInteractions(commentRepository);
    }

    // ==========================================
    // 11. LIST COMMENT RESPONSE MAPPING
    // ==========================================

    @Test
    void listCommentsMapsAuthorAndPagination() {

        AppUser actor = allowAccess();
        Defect defect = allowDefect();

        DefectComment stored = comment(
                defect,
                actor,
                1L);

        Page<DefectComment> page = new PageImpl<>(
                List.of(stored),
                PageRequest.of(1, 2),
                3);

        when(
                commentRepository
                        .findByDefect_IdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(
                                DEFECT_ID,
                                PageRequest.of(1, 2)))
                .thenReturn(page);

        Page<DefectCommentResponse> result = list(1, 2);

        assertEquals(1, result.getNumber());
        assertEquals(2, result.getSize());
        assertEquals(3, result.getTotalElements());
        assertEquals(2, result.getTotalPages());

        DefectCommentResponse response = result.getContent().get(0);

        assertEquals(COMMENT_ID, response.id());
        assertEquals(DEFECT_ID, response.defectId());
        assertEquals(ACTOR_ID, response.authorId());
        assertEquals("Test User 10", response.authorName());

        assertEquals(
                "Original comment body",
                response.body());

        assertEquals(1L, response.version());
        assertNull(response.deletedAt());
    }

    // ==========================================
    // 12. EMPTY COMMENT LIST
    // ==========================================

    @Test
    void emptyCommentListReturnsEmptyPage() {

        allowAccess();
        allowDefect();

        when(
                commentRepository
                        .findByDefect_IdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(
                                DEFECT_ID,
                                PageRequest.of(0, 10)))
                .thenReturn(
                        Page.empty(PageRequest.of(0, 10)));

        Page<DefectCommentResponse> result = list(0, 10);

        assertTrue(result.isEmpty());
        assertEquals(0, result.getTotalElements());
    }

    // ==========================================
    // 13. ARCHIVED PROJECT COMMENTS ARE READABLE
    // ==========================================

    @Test
    void archivedProjectCommentsRemainReadable() {

        allowAccess(
                Role.DEVELOPER,
                ProjectStatus.ARCHIVED);

        allowDefect();

        when(
                commentRepository
                        .findByDefect_IdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(
                                DEFECT_ID,
                                PageRequest.of(0, 10)))
                .thenReturn(
                        Page.empty(PageRequest.of(0, 10)));

        assertTrue(list(0, 10).isEmpty());
    }

    // ==========================================
    // 14. ADMIN CAN READ COMMENTS
    // ==========================================

    @Test
    void administratorCanListWithoutMembership() {

        allowAccess(
                Role.ADMIN,
                ProjectStatus.ACTIVE);

        allowDefect();

        when(
                commentRepository
                        .findByDefect_IdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(
                                DEFECT_ID,
                                PageRequest.of(0, 10)))
                .thenReturn(
                        Page.empty(PageRequest.of(0, 10)));

        assertTrue(list(0, 10).isEmpty());

        verifyNoInteractions(projectMemberRepository);
    }

    // ==========================================
    // 15. NEGATIVE PAGE
    // ==========================================

    @Test
    void negativeCommentPageReturns400() {

        allowAccess();

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> list(-1, 10));

        verifyNoInteractions(commentRepository);
    }

    // ==========================================
    // 16. EXCESSIVE PAGE SIZE
    // ==========================================

    @Test
    void excessivePageSizeReturns400() {

        allowAccess();

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> list(0, 101));

        verifyNoInteractions(commentRepository);
    }

    // ==========================================
    // 17. UPDATE OWN COMMENT
    // ==========================================

    @Test
    void authorCanUpdateComment() {

        AppUser actor = allowAccess();
        Defect defect = allowDefect();

        DefectComment stored = allowComment(
                defect,
                actor,
                1L);

        when(commentRepository.saveAndFlush(stored))
                .thenReturn(stored);

        DefectCommentResponse result = update(
                "  Updated comment body  ",
                1L);

        assertEquals(
                "Updated comment body",
                result.body());

        assertNotNull(result.editedAt());
        assertNull(result.deletedAt());

        verify(commentRepository)
                .saveAndFlush(stored);
    }

    // ==========================================
    // 18. NON-AUTHOR CANNOT EDIT
    // ==========================================

    @Test
    void nonAuthorCannotUpdateComment() {

        allowAccess();
        Defect defect = allowDefect();

        allowComment(
                defect,
                user(99L, Role.DEVELOPER),
                1L);

        assertHttpStatus(
                HttpStatus.FORBIDDEN,
                () -> update("Unauthorized edit", 1L));

        verify(commentRepository, never())
                .saveAndFlush(any(DefectComment.class));
    }

    // ==========================================
    // 19. STALE EDIT
    // ==========================================

    @Test
    void staleCommentUpdateReturns409() {

        AppUser actor = allowAccess();
        Defect defect = allowDefect();

        allowComment(
                defect,
                actor,
                2L);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                () -> update("Outdated edit", 1L));

        verify(commentRepository, never())
                .saveAndFlush(any(DefectComment.class));
    }

    // ==========================================
    // 20. DELETED COMMENT CANNOT BE EDITED
    // ==========================================

    @Test
    void deletedCommentCannotBeUpdated() {

        allowAccess();
        allowDefect();

        // Active-comment repository returns empty.

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                () -> update("Edited text", 0L));

        verify(commentRepository, never())
                .saveAndFlush(any(DefectComment.class));
    }

    // ==========================================
    // 21. UPDATE REQUIRES VALID VERSION
    // ==========================================

    @Test
    void missingUpdateVersionReturns400() {

        allowAccess();

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> update("Edited text", null));

        verifyNoInteractions(commentRepository);
    }

    // ==========================================
    // 22. UPDATE REQUIRES VALID BODY
    // ==========================================

    @Test
    void blankUpdateBodyReturns400() {

        allowAccess();

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> update("   ", 0L));

        verifyNoInteractions(commentRepository);
    }

    // ==========================================
    // 23. ARCHIVED PROJECT BLOCKS EDITS
    // ==========================================

    @Test
    void archivedProjectBlocksCommentEditing() {

        allowAccess(
                Role.DEVELOPER,
                ProjectStatus.ARCHIVED);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                () -> update("Edited text", 0L));

        verifyNoInteractions(commentRepository);
    }

    // ==========================================
    // 24. CONCURRENT EDIT
    // ==========================================

    @Test
    void concurrentCommentUpdateReturns409() {

        AppUser actor = allowAccess();
        Defect defect = allowDefect();

        DefectComment stored = allowComment(
                defect,
                actor,
                1L);

        when(commentRepository.saveAndFlush(stored))
                .thenThrow(
                        new OptimisticLockingFailureException(
                                "Concurrent update"));

        assertHttpStatus(
                HttpStatus.CONFLICT,
                () -> update("Updated body", 1L));
    }

    // ==========================================
    // 25. SOFT DELETE OWN COMMENT
    // ==========================================

    @Test
    void authorCanSoftDeleteComment() {

        AppUser actor = allowAccess();
        Defect defect = allowDefect();

        DefectComment stored = allowComment(
                defect,
                actor,
                1L);

        when(commentRepository.saveAndFlush(stored))
                .thenReturn(stored);

        delete(1L);

        assertNotNull(stored.getDeletedAt());

        assertEquals(
                "Original comment body",
                stored.getBody());

        assertNull(stored.getEditedAt());

        verify(commentRepository)
                .saveAndFlush(stored);

        verify(commentRepository, never())
                .delete(any(DefectComment.class));
    }

    // ==========================================
    // 26. NON-AUTHOR CANNOT DELETE
    // ==========================================

    @Test
    void nonAuthorCannotDeleteComment() {

        allowAccess();
        Defect defect = allowDefect();

        allowComment(
                defect,
                user(99L, Role.DEVELOPER),
                1L);

        assertHttpStatus(
                HttpStatus.FORBIDDEN,
                () -> delete(1L));

        verify(commentRepository, never())
                .saveAndFlush(any(DefectComment.class));
    }

    // ==========================================
    // 27. STALE DELETE
    // ==========================================

    @Test
    void staleCommentDeletionReturns409() {

        AppUser actor = allowAccess();
        Defect defect = allowDefect();

        allowComment(
                defect,
                actor,
                2L);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                () -> delete(1L));

        verify(commentRepository, never())
                .saveAndFlush(any(DefectComment.class));
    }

    // ==========================================
    // 28. ALREADY DELETED COMMENT
    // ==========================================

    @Test
    void alreadyDeletedCommentReturns404() {

        allowAccess();
        allowDefect();

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                () -> delete(1L));

        verify(commentRepository, never())
                .saveAndFlush(any(DefectComment.class));
    }

    // ==========================================
    // 29. DELETE REQUIRES VALID VERSION
    // ==========================================

    @Test
    void negativeDeleteVersionReturns400() {

        allowAccess();

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> delete(-1L));

        verifyNoInteractions(commentRepository);
    }

    // ==========================================
    // 30. ARCHIVED PROJECT BLOCKS DELETION
    // ==========================================

    @Test
    void archivedProjectBlocksCommentDeletion() {

        allowAccess(
                Role.DEVELOPER,
                ProjectStatus.ARCHIVED);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                () -> delete(1L));

        verifyNoInteractions(commentRepository);
    }

    // ==========================================
    // 31. CONCURRENT DELETION
    // ==========================================

    @Test
    void concurrentCommentDeletionReturns409() {

        AppUser actor = allowAccess();
        Defect defect = allowDefect();

        DefectComment stored = allowComment(
                defect,
                actor,
                1L);

        when(commentRepository.saveAndFlush(stored))
                .thenThrow(
                        new OptimisticLockingFailureException(
                                "Concurrent deletion"));

        assertHttpStatus(
                HttpStatus.CONFLICT,
                () -> delete(1L));
    }

    // ==========================================
    // 32. PROJECT ISOLATION DURING DELETION
    // ==========================================

    @Test
    void cannotDeleteCommentThroughWrongProject() {

        allowAccess();

        // Defect belongs to another project.

        allowDefect(999L);

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                () -> delete(1L));

        verifyNoInteractions(commentRepository);
    }
}
