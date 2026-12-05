
package com.devtrack.integration;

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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@Rollback
class ReleaseReadinessDatabaseGuardTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long MANAGER_ID = 2L;
    private static final Long DEFECT_ID = 312L;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DefectRepository defectRepository;

    @Autowired
    private ProjectReleaseRepository releaseRepository;

    @Autowired
    private ReleaseDefectRepository associationRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Project project;
    private AppUser manager;
    private Defect defect;

    @BeforeEach
    void setUp() {

        project = projectRepository.findById(
                PROJECT_ID
        ).orElseThrow();

        manager = userRepository.findById(
                MANAGER_ID
        ).orElseThrow();

        defect = defectRepository.findById(
                DEFECT_ID
        ).orElseThrow();

        assertEquals(
                PROJECT_ID,
                defect.getProject().getId()
        );
    }

    // ==========================================
    // TEMPORARY RELEASE FIXTURE
    // ==========================================

    private ProjectRelease createRelease() {

        ProjectRelease release = new ProjectRelease();

        release.setProject(project);
        release.setCreatedBy(manager);
        release.setName("V8 Database Readiness Test");

        release.setVersionLabel(
                "v8-test-" + UUID.randomUUID()
        );

        release.setStatus(
                ReleaseStatus.IN_PROGRESS
        );

        release.setReleasedAt(null);

        return releaseRepository.saveAndFlush(
                release
        );
    }

    private void linkDefect(
            ProjectRelease release
    ) {

        ReleaseDefect link = new ReleaseDefect();

        link.setRelease(release);
        link.setDefect(defect);
        link.setLinkedBy(manager);

        associationRepository.saveAndFlush(link);
    }

    // ==========================================
    // SQL HELPERS
    // ==========================================

    private void changeDefectStatus(
            DefectStatus status
    ) {

        int affected = jdbcTemplate.update(
                """
                UPDATE defects
                SET status = ?
                WHERE id = ?
                """,
                status.name(),
                DEFECT_ID
        );

        assertEquals(1, affected);
    }

    private int finalizeViaSql(
            ProjectRelease release
    ) {

        return jdbcTemplate.update(
                """
                UPDATE project_releases
                SET status = 'RELEASED',
                    released_at = CURRENT_TIMESTAMP,
                    updated_at = CURRENT_TIMESTAMP,
                    version = version + 1
                WHERE id = ?
                """,
                release.getId()
        );
    }

    private void assertBlocksFinalization(
            DefectStatus status
    ) {

        ProjectRelease release = createRelease();

        changeDefectStatus(status);
        linkDefect(release);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> finalizeViaSql(release)
        );
    }

    private void assertAllowsFinalization(
            DefectStatus status
    ) {

        ProjectRelease release = createRelease();

        changeDefectStatus(status);
        linkDefect(release);

        assertEquals(
                1,
                finalizeViaSql(release)
        );

        String storedStatus =
                jdbcTemplate.queryForObject(
                        """
                        SELECT status
                        FROM project_releases
                        WHERE id = ?
                        """,
                        String.class,
                        release.getId()
                );

        assertEquals(
                "RELEASED",
                storedStatus
        );
    }

    // ==========================================
    // GROUP 1 — DATABASE FINALIZATION GATE
    // ==========================================

    @Test
    void newDefectBlocksDirectSqlFinalization() {

        assertBlocksFinalization(
                DefectStatus.NEW
        );
    }

    @Test
    void inProgressDefectBlocksDirectSqlFinalization() {

        assertBlocksFinalization(
                DefectStatus.IN_PROGRESS
        );
    }

    @Test
    void resolvedDefectBlocksDirectSqlFinalization() {

        assertBlocksFinalization(
                DefectStatus.RESOLVED
        );
    }

    @Test
    void verifiedDefectAllowsDirectSqlFinalization() {

        assertAllowsFinalization(
                DefectStatus.VERIFIED
        );
    }

    @Test
    void closedDefectAllowsDirectSqlFinalization() {

        assertAllowsFinalization(
                DefectStatus.CLOSED
        );
    }

    @Test
    void rejectedDefectAllowsDirectSqlFinalization() {

        assertAllowsFinalization(
                DefectStatus.REJECTED
        );
    }

    // ==========================================
    // GROUP 2 — AFTER FINALIZATION
    // ==========================================

    @Test
    void releasedDefectCannotBecomeUnready() {

        ProjectRelease release = createRelease();

        changeDefectStatus(DefectStatus.VERIFIED);
        linkDefect(release);

        assertEquals(
                1,
                finalizeViaSql(release)
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> changeDefectStatus(
                        DefectStatus.IN_PROGRESS
                )
        );
    }

    @Test
    void releasedDefectCanRemainReleaseReady() {

        ProjectRelease release = createRelease();

        changeDefectStatus(DefectStatus.VERIFIED);
        linkDefect(release);

        assertEquals(
                1,
                finalizeViaSql(release)
        );

        changeDefectStatus(DefectStatus.CLOSED);

        String storedStatus =
                jdbcTemplate.queryForObject(
                        """
                        SELECT status
                        FROM defects
                        WHERE id = ?
                        """,
                        String.class,
                        DEFECT_ID
                );

        assertEquals("CLOSED", storedStatus);
    }

    // ==========================================
    // GROUP 3 — INTEGRITY AND EMPTY RELEASES
    // ==========================================

    @Test
    void linkedDefectCannotChangeProject() {

        ProjectRelease release = createRelease();

        linkDefect(release);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE defects
                        SET project_id = ?
                        WHERE id = ?
                        """,
                        999999999L,
                        DEFECT_ID
                )
        );
    }

    @Test
    void releaseWithoutLinkedDefectsCanFinalize() {

        ProjectRelease release = createRelease();

        assertEquals(
                1,
                finalizeViaSql(release)
        );

        String storedStatus =
                jdbcTemplate.queryForObject(
                        """
                        SELECT status
                        FROM project_releases
                        WHERE id = ?
                        """,
                        String.class,
                        release.getId()
                );

        assertEquals("RELEASED", storedStatus);
    }
}
