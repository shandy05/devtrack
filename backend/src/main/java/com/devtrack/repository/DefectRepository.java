
package com.devtrack.repository;

import com.devtrack.entity.Defect;
import com.devtrack.enums.DefectPriority;
import com.devtrack.enums.DefectSeverity;
import com.devtrack.enums.DefectStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import org.springframework.stereotype.Repository;

@Repository
public interface DefectRepository
        extends JpaRepository<Defect, Long>,
        JpaSpecificationExecutor<Defect> {

    // ==========================================
    // 1. FIND ALL DEFECTS IN A PROJECT
    // ==========================================

    Page<Defect> findByProject_Id(
            Long projectId,
            Pageable pageable);

    // ==========================================
    // 2. FILTER DEFECTS BY STATUS
    // ==========================================

    Page<Defect> findByProject_IdAndStatus(
            Long projectId,
            DefectStatus status,
            Pageable pageable);

    // ==========================================
    // 3. FILTER DEFECTS BY PRIORITY
    // ==========================================

    Page<Defect> findByProject_IdAndPriority(
            Long projectId,
            DefectPriority priority,
            Pageable pageable);

    // ==========================================
    // 4. FILTER DEFECTS BY SEVERITY
    // ==========================================

    Page<Defect> findByProject_IdAndSeverity(
            Long projectId,
            DefectSeverity severity,
            Pageable pageable);

    // ==========================================
    // 5. PROJECT ASSIGNMENTS
    // ==========================================

    Page<Defect> findByProject_IdAndAssignedTo_Id(
            Long projectId,
            Long assigneeId,
            Pageable pageable);

    // ==========================================
    // 6. PROJECT REPORTS
    // ==========================================

    Page<Defect> findByProject_IdAndReportedBy_Id(
            Long projectId,
            Long reporterId,
            Pageable pageable);

    // ==========================================
    // 7. ALL ASSIGNED DEFECTS
    // ==========================================

    Page<Defect> findByAssignedTo_Id(
            Long assigneeId,
            Pageable pageable);

    // ==========================================
    // 8. ALL REPORTED DEFECTS
    // ==========================================

    Page<Defect> findByReportedBy_Id(
            Long reporterId,
            Pageable pageable);

    // ==========================================
    // 9. VERIFY DEFECT PROJECT
    // ==========================================

    boolean existsByIdAndProject_Id(
            Long defectId,
            Long projectId);

    // ==========================================
    // 10. COUNT PROJECT DEFECTS
    // ==========================================

    long countByProject_Id(
            Long projectId);

    // ==========================================
    // 11. COUNT DEFECTS BY STATUS
    // ==========================================

    long countByProject_IdAndStatus(
            Long projectId,
            DefectStatus status);
}
