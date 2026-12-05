
package com.devtrack.repository;

import com.devtrack.entity.ProjectRelease;
import com.devtrack.enums.DefectStatus;
import com.devtrack.enums.ReleaseStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.Set;

public interface ProjectReleaseRepository
        extends JpaRepository<ProjectRelease, Long> {

    // ==========================================
    // LIST PROJECT RELEASES
    // ==========================================

    @EntityGraph(attributePaths = { "createdBy" })
    Page<ProjectRelease> findByProject_IdOrderByCreatedAtDescIdDesc(
            Long projectId,
            Pageable pageable);

    // ==========================================
    // FIND RELEASE WITH PROJECT ISOLATION
    // ==========================================

    @EntityGraph(attributePaths = { "createdBy" })
    Optional<ProjectRelease> findByIdAndProject_Id(
            Long releaseId,
            Long projectId);

    // ==========================================
    // PREVENT DUPLICATE VERSION LABELS
    // ==========================================

    boolean existsByProject_IdAndVersionLabel(
            Long projectId,
            String versionLabel);

    // ==========================================
    // COUNT RELEASES BY STATUS
    // ==========================================

    long countByProject_IdAndStatus(
            Long projectId,
            ReleaseStatus status);

    // ==========================================
    // COUNT UNREADY DEFECTS - NEW
    // ==========================================
    //
    // Counts linked defects whose statuses are
    // NOT among the approved release-ready states.
    //
    // The query is scoped to one release.
    // ==========================================

    @Query("""
            SELECT COUNT(rd)
            FROM ReleaseDefect rd
            WHERE rd.release.id = :releaseId
              AND rd.defect.status NOT IN :readyStatuses
            """)
    long countUnreadyDefects(
            @Param("releaseId") Long releaseId,

            @Param("readyStatuses") Set<DefectStatus> readyStatuses);
}
