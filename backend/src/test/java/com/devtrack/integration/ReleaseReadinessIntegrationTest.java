
package com.devtrack.integration;

import com.devtrack.dto.release.ChangeReleaseStatusRequest;
import com.devtrack.dto.release.ProjectReleaseResponse;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Defect;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectRelease;
import com.devtrack.entity.ReleaseDefect;

import com.devtrack.enums.DefectStatus;
import com.devtrack.enums.ReleaseStatus;

import com.devtrack.repository.DefectRepository;
import com.devtrack.repository.ProjectReleaseRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.ReleaseDefectRepository;
import com.devtrack.repository.UserRepository;

import com.devtrack.service.ProjectReleaseService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@Rollback
class ReleaseReadinessIntegrationTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long MANAGER_ID = 2L;
    private static final Long DEFECT_ID = 312L;

    private static final Set<DefectStatus> READY_STATUSES = Set.of(
            DefectStatus.VERIFIED,
            DefectStatus.CLOSED,
            DefectStatus.REJECTED);

    @Autowired
    private ProjectReleaseRepository releaseRepository;

    @Autowired
    private ReleaseDefectRepository releaseDefectRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DefectRepository defectRepository;

    @Autowired
    private ProjectReleaseService releaseService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Project project;
    private AppUser manager;
    private Defect defect;

    // ==========================================
    // EXISTING TEST FIXTURES
    // ==========================================

    @BeforeEach
    void setUp() {

        project = projectRepository.findById(
                PROJECT_ID).orElseThrow();

        manager = userRepository.findById(
                MANAGER_ID).orElseThrow();

        defect = defectRepository.findById(
                DEFECT_ID).orElseThrow();

        assertEquals(
                PROJECT_ID,
                defect.getProject().getId());
    }

    // ==========================================
    // TEMPORARY RELEASE
    // ==========================================

    private ProjectRelease createInProgressRelease() {

        ProjectRelease release = new ProjectRelease();

        release.setProject(project);
        release.setCreatedBy(manager);

        release.setName(
                "Release Readiness Integration Test");

        release.setVersionLabel(
                "readiness-" + UUID.randomUUID());

        release.setStatus(
                ReleaseStatus.IN_PROGRESS);

        release.setReleasedAt(null);

        return releaseRepository.saveAndFlush(release);
    }

    // ==========================================
    // TEMPORARY ASSOCIATION
    // ==========================================

    private void linkExistingDefect(
            ProjectRelease release) {

        ReleaseDefect association = new ReleaseDefect();

        association.setRelease(release);
        association.setDefect(defect);
        association.setLinkedBy(manager);

        releaseDefectRepository.saveAndFlush(
                association);
    }

    // ==========================================
    // SET DEFECT STATUS WITHIN TEST TRANSACTION
    // ==========================================
    //
    // Direct SQL is intentional here:
    // the test focuses on persisted status values
    // seen by the readiness query.
    //
    // @Rollback restores the original defect status.
    // ==========================================

    private void setDefectStatus(
            DefectStatus status) {

        int updated = jdbcTemplate.update(
                """
                        UPDATE defects
                        SET status = ?
                        WHERE id = ?
                        """,
                status.name(),
                DEFECT_ID);

        assertEquals(1, updated);
    }

    // ==========================================
    // RELEASE FINALIZATION REQUEST
    // ==========================================

    private ProjectReleaseResponse finalizeRelease(
            ProjectRelease release) {

        return releaseService.changeReleaseStatus(
                PROJECT_ID,
                release.getId(),
                new ChangeReleaseStatusRequest(
                        ReleaseStatus.RELEASED,
                        release.getVersion(),
                        null),
                MANAGER_ID);
    }

    // ==========================================
    // ASSERT BLOCKED DEFECT STATUS
    // ==========================================

    private void assertStatusBlocksRelease(
            DefectStatus status) {

        ProjectRelease release = createInProgressRelease();

        linkExistingDefect(release);
        setDefectStatus(status);

        assertEquals(
                1L,
                releaseRepository.countUnreadyDefects(
                        release.getId(),
                        READY_STATUSES));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> finalizeRelease(release));

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode());
    }

    // ==========================================
    // ASSERT RELEASE-READY DEFECT STATUS
    // ==========================================

    private void assertStatusAllowsRelease(
            DefectStatus status) {

        ProjectRelease release = createInProgressRelease();

        linkExistingDefect(release);
        setDefectStatus(status);

        assertEquals(
                0L,
                releaseRepository.countUnreadyDefects(
                        release.getId(),
                        READY_STATUSES));

        ProjectReleaseResponse response = finalizeRelease(release);

        assertEquals(
                ReleaseStatus.RELEASED,
                response.status());

        assertNotNull(response.releasedAt());

        assertEquals(
                1L,
                response.version());
    }

    // ==========================================
    // TEST 1 — NEW DEFECT BLOCKS RELEASE
    // ==========================================

    @Test
    void newDefectBlocksRelease() {

        assertStatusBlocksRelease(
                DefectStatus.NEW);
    }

    // ==========================================
    // TEST 2 — IN PROGRESS BLOCKS RELEASE
    // ==========================================

    @Test
    void inProgressDefectBlocksRelease() {

        assertStatusBlocksRelease(
                DefectStatus.IN_PROGRESS);
    }

    // ==========================================
    // TEST 3 — RESOLVED IS NOT YET VERIFIED
    // ==========================================

    @Test
    void resolvedDefectBlocksRelease() {

        assertStatusBlocksRelease(
                DefectStatus.RESOLVED);
    }

    // ==========================================
    // TEST 4 — REOPENED BLOCKS RELEASE
    // ==========================================

    @Test
    void reopenedDefectBlocksRelease() {

        assertStatusBlocksRelease(
                DefectStatus.REOPENED);
    }

    // ==========================================
    // TEST 5 — VERIFIED ALLOWS RELEASE
    // ==========================================

    @Test
    void verifiedDefectAllowsRelease() {

        assertStatusAllowsRelease(
                DefectStatus.VERIFIED);
    }

    // ==========================================
    // TEST 6 — CLOSED ALLOWS RELEASE
    // ==========================================

    @Test
    void closedDefectAllowsRelease() {

        assertStatusAllowsRelease(
                DefectStatus.CLOSED);
    }

    // ==========================================
    // TEST 7 — REJECTED ALLOWS RELEASE
    // ==========================================

    @Test
    void rejectedDefectAllowsRelease() {

        assertStatusAllowsRelease(
                DefectStatus.REJECTED);
    }

    // ==========================================
    // TEST 8 — NO LINKED DEFECTS
    // ==========================================

    @Test
    void releaseWithoutLinkedDefectsCanBeFinalized() {

        ProjectRelease release = createInProgressRelease();

        assertEquals(
                0L,
                releaseRepository.countUnreadyDefects(
                        release.getId(),
                        READY_STATUSES));

        ProjectReleaseResponse response = finalizeRelease(release);

        assertEquals(
                ReleaseStatus.RELEASED,
                response.status());

        assertNotNull(response.releasedAt());

        assertEquals(
                1L,
                response.version());
    }
}
