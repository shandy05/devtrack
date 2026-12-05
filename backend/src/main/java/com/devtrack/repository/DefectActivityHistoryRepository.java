
package com.devtrack.repository;

import com.devtrack.entity.DefectActivityHistory;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DefectActivityHistoryRepository
        extends JpaRepository<DefectActivityHistory, Long> {

    // ==========================================
    // GET DEFECT ACTIVITY TIMELINE
    // ==========================================

    Page<DefectActivityHistory> findByDefect_IdOrderByOccurredAtDescIdDesc(
            Long defectId,
            Pageable pageable);

    // ==========================================
    // COUNT ACTIVITIES FOR A DEFECT
    // ==========================================

    long countByDefect_Id(Long defectId);

}
