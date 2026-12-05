
package com.devtrack.repository;

import com.devtrack.entity.DefectComment;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DefectCommentRepository
        extends JpaRepository<DefectComment, Long> {

    // ==========================================
    // GET ACTIVE COMMENTS FOR A DEFECT
    // ==========================================
    //
    // Excludes soft-deleted comments.
    // Newest comments appear first.
    //
    // Fetch the author together with the comment
    // to avoid additional author lookup queries.
    // ==========================================

    @EntityGraph(attributePaths = { "author" })
    Page<DefectComment> findByDefect_IdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(
            Long defectId,
            Pageable pageable);

    // ==========================================
    // FIND ONE ACTIVE COMMENT
    // ==========================================
    //
    // Requires the comment to belong to the
    // supplied defect.
    //
    // Deleted comments are excluded.
    // ==========================================

    @EntityGraph(attributePaths = { "author" })
    Optional<DefectComment> findByIdAndDefect_IdAndDeletedAtIsNull(
            Long commentId,
            Long defectId);

    // ==========================================
    // COUNT ACTIVE COMMENTS
    // ==========================================

    long countByDefect_IdAndDeletedAtIsNull(
            Long defectId);
}
