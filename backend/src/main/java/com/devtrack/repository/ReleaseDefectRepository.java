
package com.devtrack.repository;

import com.devtrack.entity.ReleaseDefect;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ReleaseDefectRepository
        extends JpaRepository<ReleaseDefect, Long> {

    // ==========================================
    // LIST DEFECTS LINKED TO A RELEASE
    // ==========================================

    @EntityGraph(attributePaths = {
            "defect",
            "linkedBy"
    })
    Page<ReleaseDefect> findByRelease_IdOrderByLinkedAtDescIdDesc(
            Long releaseId,
            Pageable pageable);

    // ==========================================
    // FIND A SPECIFIC RELEASE-DEFECT LINK
    // ==========================================

    Optional<ReleaseDefect> findByRelease_IdAndDefect_Id(
            Long releaseId,
            Long defectId);

    // ==========================================
    // CHECK FOR A DUPLICATE LINK
    // ==========================================

    boolean existsByRelease_IdAndDefect_Id(
            Long releaseId,
            Long defectId);

    // ==========================================
    // COUNT LINKED DEFECTS
    // ==========================================

    long countByRelease_Id(
            Long releaseId);

    // ==========================================
    // FIND RELEASE LINKS FOR A DEFECT
    // ==========================================

    @EntityGraph(attributePaths = { "release" })
    Page<ReleaseDefect> findByDefect_IdOrderByLinkedAtDescIdDesc(
            Long defectId,
            Pageable pageable);
}
