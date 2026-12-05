
package com.devtrack.repository;

import com.devtrack.dto.release.ReleaseBlockingDefectResponse;
import com.devtrack.entity.ReleaseDefect;
import com.devtrack.enums.DefectStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Set;

public interface ReleaseBlockingDefectRepository
        extends Repository<ReleaseDefect, Long> {

    // ==========================================
    // PAGINATED BLOCKING DEFECTS
    // ==========================================
    //
    // Fetches only defects that are not release
    // ready, using a DTO constructor projection.
    //
    // LEFT JOIN keeps unassigned defects in
    // the results.
    //
    // The release scope is enforced by releaseId.
    // Project authorization is checked in service.
    // ==========================================

    @Query(value = """
            SELECT new com.devtrack.dto.release.ReleaseBlockingDefectResponse(
                d.id,
                d.title,
                d.status,
                d.priority,
                assignee.id,
                assignee.fullName,
                rd.linkedAt
            )
            FROM ReleaseDefect rd
            JOIN rd.defect d
            LEFT JOIN d.assignedTo assignee
            WHERE rd.release.id = :releaseId
              AND d.status NOT IN :readyStatuses
            ORDER BY rd.linkedAt DESC, rd.id DESC
            """, countQuery = """
            SELECT COUNT(rd)
            FROM ReleaseDefect rd
            JOIN rd.defect d
            WHERE rd.release.id = :releaseId
              AND d.status NOT IN :readyStatuses
            """)
    Page<ReleaseBlockingDefectResponse> findBlockingDefects(
            @Param("releaseId") Long releaseId,

            @Param("readyStatuses") Set<DefectStatus> readyStatuses,

            Pageable pageable);
}
