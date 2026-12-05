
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

import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@Rollback
class ReleasePersistenceIntegrationTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long MANAGER_ID = 2L;
    private static final Long DEFECT_ID = 312L;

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
    private EntityManager entityManager;

    private Project project;
    private AppUser manager;
    private Defect defect;

    // ==========================================
    // EXISTING DATABASE FIXTURES
    // ==========================================

    @BeforeEach
    void setUp() {

        project = projectRepository.findById(PROJECT_ID)
                .orElseThrow(() -> new IllegalStateException(
                        "Integration fixture: Project #1 missing"));

        manager = userRepository.findById(MANAGER_ID)
                .orElseThrow(() -> new IllegalStateException(
                        "Integration fixture: Manager #2 missing"));

        defect = defectRepository.findById(DEFECT_ID)
                .orElseThrow(() -> new IllegalStateException(
                        "Integration fixture: Defect #312 missing"));

        assertEquals(
                PROJECT_ID,
                defect.getProject().getId());
    }

    // ==========================================
    // TEST FIXTURE HELPERS
    // ==========================================

    private String uniqueVersionLabel() {

        return "it-" + UUID.randomUUID();
    }

    private ProjectRelease createRelease() {

        return createRelease(uniqueVersionLabel());
    }

    private ProjectRelease createRelease(
            String versionLabel) {

        ProjectRelease release = new ProjectRelease();

        release.setProject(project);
        release.setCreatedBy(manager);

        release.setName("Integration Test Release");
        release.setVersionLabel(versionLabel);

        release.setDescription(
                "Temporary release created by integration tests");

        release.setStatus(ReleaseStatus.DRAFT);

        release.setPlannedReleaseAt(
                OffsetDateTime.now(ZoneOffset.UTC)
                        .plusDays(30));

        release.setReleasedAt(null);

        return releaseRepository.saveAndFlush(release);
    }

    private ReleaseDefect linkDefect(
            ProjectRelease release) {

        ReleaseDefect association = new ReleaseDefect();

        association.setRelease(release);
        association.setDefect(defect);
        association.setLinkedBy(manager);

        return releaseDefectRepository.saveAndFlush(
                association);
    }

    // ==========================================
    // GROUP 1 — RELEASE PERSISTENCE
    // ==========================================

    @Test
    void newReleasePersistsWithGeneratedFields() {

        ProjectRelease saved = createRelease();

        assertNotNull(saved.getId());
        assertNotNull(saved.getCreatedAt());
        assertNotNull(saved.getUpdatedAt());

        assertEquals(0L, saved.getVersion());
        assertEquals(ReleaseStatus.DRAFT, saved.getStatus());

        assertEquals(
                PROJECT_ID,
                saved.getProject().getId());

        assertEquals(
                MANAGER_ID,
                saved.getCreatedBy().getId());

        assertNull(saved.getReleasedAt());
    }

    @Test
    void projectScopedLookupFindsCorrectRelease() {

        ProjectRelease saved = createRelease();

        var result = releaseRepository
                .findByIdAndProject_Id(
                        saved.getId(),
                        PROJECT_ID);

        assertTrue(result.isPresent());

        assertEquals(
                saved.getId(),
                result.orElseThrow().getId());

        assertTrue(
                releaseRepository
                        .findByIdAndProject_Id(
                                saved.getId(),
                                999999999L)
                        .isEmpty());
    }

    @Test
    void duplicateVersionLabelViolatesDatabaseConstraint() {

        String versionLabel = uniqueVersionLabel();

        createRelease(versionLabel);

        ProjectRelease duplicate = new ProjectRelease();

        duplicate.setProject(project);
        duplicate.setCreatedBy(manager);
        duplicate.setName("Duplicate Integration Release");
        duplicate.setVersionLabel(versionLabel);
        duplicate.setStatus(ReleaseStatus.DRAFT);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> releaseRepository.saveAndFlush(
                        duplicate));
    }

    @Test
    void versionLabelLookupFindsExistingRelease() {

        String versionLabel = uniqueVersionLabel();

        createRelease(versionLabel);

        assertTrue(
                releaseRepository
                        .existsByProject_IdAndVersionLabel(
                                PROJECT_ID,
                                versionLabel));

        assertFalse(
                releaseRepository
                        .existsByProject_IdAndVersionLabel(
                                PROJECT_ID,
                                uniqueVersionLabel()));
    }

    @Test
    void projectReleaseListingUsesNewestFirstOrder() {

        ProjectRelease saved = createRelease();

        Page<ProjectRelease> page = releaseRepository
                .findByProject_IdOrderByCreatedAtDescIdDesc(
                        PROJECT_ID,
                        PageRequest.of(0, 100));

        assertFalse(page.isEmpty());

        assertTrue(
                page.getContent()
                        .stream()
                        .anyMatch(release -> release.getId().equals(
                                saved.getId())));

        var items = page.getContent();

        for (int i = 1; i < items.size(); i++) {

            ProjectRelease previous = items.get(i - 1);
            ProjectRelease current = items.get(i);

            int dateOrder = previous.getCreatedAt()
                    .compareTo(current.getCreatedAt());

            assertTrue(
                    dateOrder > 0 ||
                            (dateOrder == 0 &&
                                    previous.getId() > current.getId()),
                    "Releases must be newest first");
        }
    }

    @Test
    void statusCountIncludesNewDraftRelease() {

        long before = releaseRepository
                .countByProject_IdAndStatus(
                        PROJECT_ID,
                        ReleaseStatus.DRAFT);

        createRelease();

        long after = releaseRepository
                .countByProject_IdAndStatus(
                        PROJECT_ID,
                        ReleaseStatus.DRAFT);

        assertEquals(before + 1, after);
    }

    // ==========================================
    // GROUP 2 — RELEASE STATUS PERSISTENCE
    // ==========================================

    @Test
    void lifecycleStatusesPersistAndIncrementVersion() {

        ProjectRelease release = createRelease();

        assertEquals(0L, release.getVersion());

        release.setStatus(ReleaseStatus.PLANNED);

        releaseRepository.saveAndFlush(release);

        assertEquals(1L, release.getVersion());

        release.setStatus(ReleaseStatus.IN_PROGRESS);

        releaseRepository.saveAndFlush(release);

        assertEquals(2L, release.getVersion());

        OffsetDateTime releasedAt = OffsetDateTime
                .now(ZoneOffset.UTC)
                .truncatedTo(ChronoUnit.MICROS);

        release.setStatus(ReleaseStatus.RELEASED);
        release.setReleasedAt(releasedAt);

        releaseRepository.saveAndFlush(release);

        assertEquals(3L, release.getVersion());

        entityManager.clear();

        ProjectRelease stored = releaseRepository.findById(
                release.getId()).orElseThrow();

        assertEquals(
                ReleaseStatus.RELEASED,
                stored.getStatus());

        assertNotNull(stored.getReleasedAt());

        assertEquals(
                releasedAt.toInstant(),
                stored.getReleasedAt().toInstant());

        assertEquals(3L, stored.getVersion());
    }

    @Test
    void releasedStateWithoutTimestampIsRejectedByDatabase() {

        ProjectRelease release = createRelease();

        release.setStatus(ReleaseStatus.RELEASED);
        release.setReleasedAt(null);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> releaseRepository.saveAndFlush(release));
    }

    @Test
    void draftStateWithReleasedTimestampIsRejectedByDatabase() {

        ProjectRelease release = createRelease();

        release.setStatus(ReleaseStatus.DRAFT);

        release.setReleasedAt(
                OffsetDateTime.now(ZoneOffset.UTC));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> releaseRepository.saveAndFlush(release));
    }

    // ==========================================
    // GROUP 3 — OPTIMISTIC LOCKING
    // ==========================================

    @Test
    void metadataUpdateIncrementsJpaVersion() {

        ProjectRelease release = createRelease();

        Long releaseId = release.getId();

        assertEquals(0L, release.getVersion());

        release.setName(
                "Integration Release Candidate");

        releaseRepository.saveAndFlush(release);

        assertEquals(1L, release.getVersion());

        entityManager.clear();

        ProjectRelease stored = releaseRepository.findById(
                releaseId).orElseThrow();

        assertEquals(
                "Integration Release Candidate",
                stored.getName());

        assertEquals(1L, stored.getVersion());
    }

    @Test
    void staleDetachedVersionIsRejectedByHibernate() {

        ProjectRelease release = createRelease();

        Long releaseId = release.getId();

        entityManager.flush();
        entityManager.clear();

        ProjectRelease stale = releaseRepository.findById(
                releaseId).orElseThrow();

        assertEquals(0L, stale.getVersion());

        // Detach the old version from the
        // current JPA persistence context.

        entityManager.detach(stale);

        // Simulate a competing database update
        // inside this test's rollback-only
        // transaction. No change is committed.

        int changed = entityManager
                .createNativeQuery(
                        """
                                UPDATE project_releases
                                SET version = version + 1
                                WHERE id = :releaseId
                                """)
                .setParameter(
                        "releaseId",
                        releaseId)
                .executeUpdate();

        assertEquals(1, changed);

        stale.setName(
                "Stale Integration Update");

        RuntimeException exception = assertThrows(
                RuntimeException.class,
                () -> releaseRepository.saveAndFlush(
                        stale));

        boolean optimisticFailure = exception instanceof OptimisticLockingFailureException
                ||
                exception instanceof OptimisticLockException;

        Throwable cause = exception.getCause();

        while (!optimisticFailure &&
                cause != null) {

            optimisticFailure = cause instanceof OptimisticLockingFailureException
                    ||
                    cause instanceof OptimisticLockException;

            cause = cause.getCause();
        }

        assertTrue(
                optimisticFailure,
                "Expected a JPA optimistic locking failure");
    }

    // ==========================================
    // GROUP 4 — DEFECT ASSOCIATIONS
    // ==========================================

    @Test
    void defectAssociationPersistsWithGeneratedMetadata() {

        ProjectRelease release = createRelease();

        ReleaseDefect association = linkDefect(release);

        assertNotNull(association.getId());
        assertNotNull(association.getLinkedAt());

        assertEquals(
                release.getId(),
                association.getRelease().getId());

        assertEquals(
                DEFECT_ID,
                association.getDefect().getId());

        assertEquals(
                MANAGER_ID,
                association.getLinkedBy().getId());

        assertTrue(
                releaseDefectRepository
                        .existsByRelease_IdAndDefect_Id(
                                release.getId(),
                                DEFECT_ID));

        assertEquals(
                1L,
                releaseDefectRepository
                        .countByRelease_Id(
                                release.getId()));
    }

    @Test
    void duplicateDefectAssociationViolatesUniqueConstraint() {

        ProjectRelease release = createRelease();

        linkDefect(release);

        ReleaseDefect duplicate = new ReleaseDefect();

        duplicate.setRelease(release);
        duplicate.setDefect(defect);
        duplicate.setLinkedBy(manager);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> releaseDefectRepository
                        .saveAndFlush(duplicate));
    }

    @Test
    void linkedDefectsCanBeListedWithPagination() {

        ProjectRelease release = createRelease();

        ReleaseDefect association = linkDefect(release);

        Page<ReleaseDefect> page = releaseDefectRepository
                .findByRelease_IdOrderByLinkedAtDescIdDesc(
                        release.getId(),
                        PageRequest.of(0, 10));

        assertEquals(1L, page.getTotalElements());

        assertEquals(
                association.getId(),
                page.getContent().get(0).getId());
    }

    @Test
    void defectCanBeFoundThroughReleaseAssociations() {

        ProjectRelease release = createRelease();

        ReleaseDefect association = linkDefect(release);

        Page<ReleaseDefect> page = releaseDefectRepository
                .findByDefect_IdOrderByLinkedAtDescIdDesc(
                        DEFECT_ID,
                        PageRequest.of(0, 100));

        assertTrue(
                page.getContent()
                        .stream()
                        .anyMatch(link -> link.getId().equals(
                                association.getId())));
    }

    @Test
    void unlinkDeletesAssociationButPreservesDefect() {

        ProjectRelease release = createRelease();

        ReleaseDefect association = linkDefect(release);

        Long releaseId = release.getId();

        releaseDefectRepository.delete(association);
        releaseDefectRepository.flush();

        entityManager.clear();

        assertFalse(
                releaseDefectRepository
                        .existsByRelease_IdAndDefect_Id(
                                releaseId,
                                DEFECT_ID));

        assertTrue(
                defectRepository.existsById(
                        DEFECT_ID));

        assertTrue(
                releaseRepository.existsById(
                        releaseId));
    }
}
