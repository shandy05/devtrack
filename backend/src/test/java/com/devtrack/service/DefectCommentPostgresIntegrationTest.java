
package com.devtrack.service;

import com.devtrack.dto.comment.CreateDefectCommentRequest;
import com.devtrack.dto.comment.DefectCommentResponse;
import com.devtrack.dto.comment.UpdateDefectCommentRequest;

import com.devtrack.entity.DefectComment;
import com.devtrack.repository.DefectCommentRepository;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@Rollback
class DefectCommentPostgresIntegrationTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long DEFECT_ID = 312L;

    private static final Long DEVELOPER_ID = 1L;
    private static final Long MANAGER_ID = 2L;

    @Autowired
    private DefectCommentService commentService;

    @Autowired
    private DefectCommentRepository commentRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    // ==========================================
    // HELPER METHODS
    // ==========================================

    private DefectCommentResponse create(String body) {
        return commentService.createComment(
                PROJECT_ID,
                DEFECT_ID,
                new CreateDefectCommentRequest(body),
                DEVELOPER_ID);
    }

    private DefectCommentResponse update(
            Long commentId,
            String body,
            Long expectedVersion) {
        return commentService.updateComment(
                PROJECT_ID,
                DEFECT_ID,
                commentId,
                new UpdateDefectCommentRequest(
                        body,
                        expectedVersion),
                DEVELOPER_ID);
    }

    private void delete(
            Long commentId,
            Long expectedVersion) {
        commentService.deleteComment(
                PROJECT_ID,
                DEFECT_ID,
                commentId,
                expectedVersion,
                DEVELOPER_ID);
    }

    private DefectComment reload(Long commentId) {

        entityManager.flush();
        entityManager.clear();

        return commentRepository.findById(commentId)
                .orElseThrow();
    }

    private void assertStatus(
            HttpStatus expected,
            org.junit.jupiter.api.function.Executable operation) {

        ResponseStatusException error = assertThrows(
                ResponseStatusException.class,
                operation);

        assertEquals(expected, error.getStatusCode());
    }

    // ==========================================
    // 1. CREATE AND PERSIST COMMENT
    // ==========================================

    @Test
    void createPersistsCommentInPostgres() {

        long before = commentRepository
                .countByDefect_IdAndDeletedAtIsNull(DEFECT_ID);

        DefectCommentResponse created = create(
                "  PostgreSQL integration comment  ");

        assertNotNull(created.id());
        assertEquals(DEFECT_ID, created.defectId());
        assertEquals(DEVELOPER_ID, created.authorId());

        assertEquals(
                "PostgreSQL integration comment",
                created.body());

        assertNotNull(created.createdAt());
        assertNotNull(created.updatedAt());

        assertNull(created.editedAt());
        assertNull(created.deletedAt());

        assertEquals(0L, created.version());

        DefectComment stored = reload(created.id());

        assertEquals(created.id(), stored.getId());
        assertEquals(created.body(), stored.getBody());
        assertEquals(DEVELOPER_ID, stored.getAuthor().getId());
        assertEquals(DEFECT_ID, stored.getDefect().getId());

        assertEquals(
                before + 1,
                commentRepository
                        .countByDefect_IdAndDeletedAtIsNull(DEFECT_ID));
    }

    // ==========================================
    // 2. DATABASE ACCEPTS MAXIMUM BODY LENGTH
    // ==========================================

    @Test
    void createAcceptsFiveThousandCharacters() {

        String body = "A".repeat(5000);

        DefectCommentResponse created = create(body);

        DefectComment stored = reload(created.id());

        assertEquals(5000, stored.getBody().length());
        assertEquals(body, stored.getBody());
    }

    // ==========================================
    // 3. LIST COMMENTS WITH DATABASE PAGINATION
    // ==========================================

    @Test
    void listReturnsNewestCommentFirst() {

        long before = commentRepository
                .countByDefect_IdAndDeletedAtIsNull(DEFECT_ID);

        create("First integration comment");

        DefectCommentResponse newest = create(
                "Second integration comment");

        Page<DefectCommentResponse> result = commentService.getDefectComments(
                PROJECT_ID,
                DEFECT_ID,
                0,
                1,
                DEVELOPER_ID);

        assertEquals(0, result.getNumber());
        assertEquals(1, result.getSize());

        assertEquals(
                before + 2,
                result.getTotalElements());

        assertEquals(1, result.getContent().size());

        DefectCommentResponse first = result.getContent().get(0);

        assertEquals(newest.id(), first.id());

        assertEquals(
                "Second integration comment",
                first.body());

        assertNotNull(first.authorName());
        assertFalse(first.authorName().isBlank());
    }

    // ==========================================
    // 4. UPDATE INCREMENTS HIBERNATE VERSION
    // ==========================================

    @Test
    void updatePersistsBodyAndEditTimestamps() {

        DefectCommentResponse created = create(
                "Original integration text");

        DefectCommentResponse edited = update(
                created.id(),
                "  Updated integration text  ",
                created.version());

        assertEquals(created.id(), edited.id());

        assertEquals(
                "Updated integration text",
                edited.body());

        assertEquals(1L, edited.version());

        assertEquals(
                created.createdAt(),
                edited.createdAt());

        assertNotNull(edited.editedAt());

        assertFalse(
                edited.updatedAt().isBefore(
                        created.updatedAt()));

        DefectComment stored = reload(created.id());

        assertEquals(1L, stored.getVersion());

        assertEquals(
                "Updated integration text",
                stored.getBody());

        assertNotNull(stored.getEditedAt());
        assertNull(stored.getDeletedAt());
    }

    // ==========================================
    // 5. STALE UPDATE CANNOT OVERWRITE NEW DATA
    // ==========================================

    @Test
    void staleUpdatePreservesPersistedComment() {

        DefectCommentResponse created = create(
                "Original body");

        update(
                created.id(),
                "Current saved body",
                0L);

        assertStatus(
                HttpStatus.CONFLICT,
                () -> update(
                        created.id(),
                        "Outdated overwrite attempt",
                        0L));

        DefectComment stored = reload(created.id());

        assertEquals(
                "Current saved body",
                stored.getBody());

        assertEquals(1L, stored.getVersion());
    }

    // ==========================================
    // 6. NON-AUTHOR CANNOT UPDATE
    // ==========================================

    @Test
    void nonAuthorCannotUpdatePersistedComment() {

        DefectCommentResponse created = create(
                "Developer-owned comment");

        assertStatus(
                HttpStatus.FORBIDDEN,
                () -> commentService.updateComment(
                        PROJECT_ID,
                        DEFECT_ID,
                        created.id(),
                        new UpdateDefectCommentRequest(
                                "Manager overwrite",
                                0L),
                        MANAGER_ID));

        DefectComment stored = reload(created.id());

        assertEquals(
                "Developer-owned comment",
                stored.getBody());

        assertEquals(0L, stored.getVersion());
    }

    // ==========================================
    // 7. NON-AUTHOR CANNOT DELETE
    // ==========================================

    @Test
    void nonAuthorCannotDeletePersistedComment() {

        DefectCommentResponse created = create(
                "Protected comment");

        assertStatus(
                HttpStatus.FORBIDDEN,
                () -> commentService.deleteComment(
                        PROJECT_ID,
                        DEFECT_ID,
                        created.id(),
                        0L,
                        MANAGER_ID));

        DefectComment stored = reload(created.id());

        assertNull(stored.getDeletedAt());
        assertEquals(0L, stored.getVersion());
    }

    // ==========================================
    // 8. SOFT DELETE PRESERVES DATABASE ROW
    // ==========================================

    @Test
    void softDeleteRetainsRowButHidesComment() {

        long before = commentRepository
                .countByDefect_IdAndDeletedAtIsNull(DEFECT_ID);

        DefectCommentResponse created = create(
                "Comment that will be soft-deleted");

        delete(created.id(), 0L);

        DefectComment stored = reload(created.id());

        assertNotNull(stored.getDeletedAt());
        assertEquals(1L, stored.getVersion());

        assertEquals(
                "Comment that will be soft-deleted",
                stored.getBody());

        assertTrue(
                commentRepository
                        .findByIdAndDefect_IdAndDeletedAtIsNull(
                                created.id(),
                                DEFECT_ID)
                        .isEmpty());

        assertEquals(
                before,
                commentRepository
                        .countByDefect_IdAndDeletedAtIsNull(DEFECT_ID));

        Page<DefectCommentResponse> visible = commentService.getDefectComments(
                PROJECT_ID,
                DEFECT_ID,
                0,
                10,
                DEVELOPER_ID);

        assertFalse(
                visible.getContent()
                        .stream()
                        .anyMatch(item -> created.id().equals(item.id())));
    }

    // ==========================================
    // 9. DELETED COMMENT CANNOT BE MODIFIED
    // ==========================================

    @Test
    void deletedCommentCannotBeEditedOrDeletedAgain() {

        DefectCommentResponse created = create(
                "Temporary integration comment");

        delete(created.id(), 0L);

        assertStatus(
                HttpStatus.NOT_FOUND,
                () -> update(
                        created.id(),
                        "Attempt to restore by editing",
                        1L));

        assertStatus(
                HttpStatus.NOT_FOUND,
                () -> delete(created.id(), 1L));

        DefectComment stored = reload(created.id());

        assertNotNull(stored.getDeletedAt());
        assertEquals(1L, stored.getVersion());
    }

    // ==========================================
    // 10. STALE DELETE DOES NOT CHANGE DATABASE
    // ==========================================

    @Test
    void staleDeletePreservesActiveComment() {

        DefectCommentResponse created = create(
                "Comment requiring current version");

        update(
                created.id(),
                "Updated before deletion",
                0L);

        assertStatus(
                HttpStatus.CONFLICT,
                () -> delete(created.id(), 0L));

        DefectComment stored = reload(created.id());

        assertNull(stored.getDeletedAt());

        assertEquals(
                "Updated before deletion",
                stored.getBody());

        assertEquals(1L, stored.getVersion());
    }

    // ==========================================
    // 11. BLANK COMMENT NEVER REACHES DATABASE
    // ==========================================

    @Test
    void blankCommentDoesNotCreateDatabaseRow() {

        long before = commentRepository
                .countByDefect_IdAndDeletedAtIsNull(DEFECT_ID);

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> create("   "));

        assertEquals(
                before,
                commentRepository
                        .countByDefect_IdAndDeletedAtIsNull(DEFECT_ID));
    }

    // ==========================================
    // 12. MISSING DEFECT NEVER RECEIVES COMMENT
    // ==========================================

    @Test
    void missingDefectReturns404WithoutInsert() {

        long before = commentRepository.count();

        assertStatus(
                HttpStatus.NOT_FOUND,
                () -> commentService.createComment(
                        PROJECT_ID,
                        999999999L,
                        new CreateDefectCommentRequest(
                                "Should not be persisted"),
                        DEVELOPER_ID));

        assertEquals(before, commentRepository.count());
    }

    // ==========================================
    // 13. EXPLICIT TRANSACTION ROLLBACK
    // ==========================================
    //
    // This test runs without the test-level
    // transaction and creates its own transaction.
    //
    // It confirms that a flushed comment is
    // discarded when the transaction rolls back.
    // ==========================================

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rolledBackTransactionDoesNotPersistComment() {

        long before = commentRepository
                .countByDefect_IdAndDeletedAtIsNull(DEFECT_ID);

        AtomicReference<Long> createdId = new AtomicReference<>();

        TransactionTemplate template = new TransactionTemplate(transactionManager);

        template.execute(status -> {

            DefectCommentResponse created = create("Rollback integration test");

            createdId.set(created.id());

            assertTrue(
                    commentRepository.existsById(
                            created.id()));

            // Explicitly discard all database changes
            // made within this transaction.

            status.setRollbackOnly();

            return null;
        });

        assertNotNull(createdId.get());

        assertFalse(
                commentRepository.existsById(
                        createdId.get()));

        assertEquals(
                before,
                commentRepository
                        .countByDefect_IdAndDeletedAtIsNull(DEFECT_ID));
    }
}
