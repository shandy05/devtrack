
package com.devtrack.integration;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Defect;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectRelease;
import com.devtrack.entity.ReleaseDefect;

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

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@Rollback
class ReleaseAssociationGuardIntegrationTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long MANAGER_ID = 2L;
    private static final Long DEFECT_ID = 312L;

    @Autowired
    private ProjectReleaseRepository releaseRepository;

    @Autowired
    private ReleaseDefectRepository associationRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DefectRepository defectRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Project project;
    private AppUser manager;
    private Defect defect;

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

    private ProjectRelease createDraftRelease() {

        ProjectRelease release = new ProjectRelease();

        release.setProject(project);
        release.setCreatedBy(manager);
        release.setName("Release Guard Integration Test");

        release.setVersionLabel(
                "guard-" + UUID.randomUUID());

        release.setStatus(ReleaseStatus.DRAFT);
        release.setReleasedAt(null);

        return releaseRepository.saveAndFlush(release);
    }

    private ReleaseDefect createAssociation(
            ProjectRelease release) {

        ReleaseDefect association = new ReleaseDefect();

        association.setRelease(release);
        association.setDefect(defect);
        association.setLinkedBy(manager);

        return associationRepository.saveAndFlush(
                association);
    }

    private void makeDefectReleaseReady() {

        int updated = jdbcTemplate.update(
                """
                        UPDATE defects
                        SET status = 'VERIFIED'
                        WHERE id = ?
                        """,
                DEFECT_ID);

        assertEquals(1, updated);
    }

    private void finalizeRelease(
            ProjectRelease release) {

        release.setStatus(ReleaseStatus.RELEASED);

        release.setReleasedAt(
                OffsetDateTime.now(ZoneOffset.UTC));

        releaseRepository.saveAndFlush(release);
    }

    // ==========================================
    // 1. DRAFT: LINK AND UNLINK ALLOWED
    // ==========================================

    @Test
    void draftReleaseAllowsLinkAndUnlink() {

        ProjectRelease release = createDraftRelease();

        ReleaseDefect association = createAssociation(release);

        assertTrue(
                associationRepository
                        .existsByRelease_IdAndDefect_Id(
                                release.getId(),
                                DEFECT_ID));

        associationRepository.delete(association);
        associationRepository.flush();

        assertFalse(
                associationRepository
                        .existsByRelease_IdAndDefect_Id(
                                release.getId(),
                                DEFECT_ID));
    }

    // ==========================================
    // 2. RELEASED: INSERT REJECTED
    // ==========================================

    @Test
    void releasedReleaseRejectsAssociationInsert() {

        ProjectRelease release = createDraftRelease();

        // No linked defects, so finalization is valid.

        finalizeRelease(release);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> createAssociation(release));
    }

    // ==========================================
    // 3. CANCELLED: INSERT REJECTED
    // ==========================================

    @Test
    void cancelledReleaseRejectsAssociationInsert() {

        ProjectRelease release = createDraftRelease();

        release.setStatus(ReleaseStatus.CANCELLED);

        releaseRepository.saveAndFlush(release);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> createAssociation(release));
    }

    // ==========================================
    // 4. RELEASED: DELETE REJECTED
    // ==========================================

    @Test
    void releasedReleaseRejectsAssociationDeletion() {

        ProjectRelease release = createDraftRelease();

        // V8 requires all linked defects to be ready.
        // This change is rolled back after the test.

        makeDefectReleaseReady();

        ReleaseDefect association = createAssociation(release);

        finalizeRelease(release);

        associationRepository.delete(association);

        assertThrows(
                DataIntegrityViolationException.class,
                associationRepository::flush);
    }

    // ==========================================
    // 5. CANCELLED: DELETE REJECTED
    // ==========================================

    @Test
    void cancelledReleaseRejectsAssociationDeletion() {

        ProjectRelease release = createDraftRelease();

        ReleaseDefect association = createAssociation(release);

        release.setStatus(ReleaseStatus.CANCELLED);

        releaseRepository.saveAndFlush(release);

        associationRepository.delete(association);

        assertThrows(
                DataIntegrityViolationException.class,
                associationRepository::flush);
    }

    // ==========================================
    // 6. DIRECT ASSOCIATION UPDATE REJECTED
    // ==========================================

    @Test
    void directAssociationUpdateIsRejected() {

        ProjectRelease release = createDraftRelease();

        ReleaseDefect association = createAssociation(release);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                                UPDATE release_defects
                                SET linked_by_id = ?
                                WHERE id = ?
                                """,
                        MANAGER_ID,
                        association.getId()));
    }
}
