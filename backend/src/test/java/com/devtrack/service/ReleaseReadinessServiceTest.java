
package com.devtrack.service;

import com.devtrack.dto.release.ReleaseReadinessResponse;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectRelease;

import com.devtrack.enums.DefectStatus;
import com.devtrack.enums.ProjectStatus;
import com.devtrack.enums.ReleaseStatus;
import com.devtrack.enums.Role;

import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectReleaseRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.ReleaseDefectRepository;
import com.devtrack.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReleaseReadinessServiceTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long RELEASE_ID = 1L;
    private static final Long USER_ID = 2L;

    private static final Set<DefectStatus> READY_STATUSES = Set.of(
            DefectStatus.VERIFIED,
            DefectStatus.CLOSED,
            DefectStatus.REJECTED);

    // ==========================================
    // MOCKS
    // ==========================================

    @Mock
    private ProjectReleaseRepository releaseRepository;

    @Mock
    private ReleaseDefectRepository releaseDefectRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private ProjectMemberRepository projectMemberRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AppUser actor;

    @Mock
    private Project project;

    @Mock
    private ProjectRelease release;

    @InjectMocks
    private ReleaseReadinessService service;

    // ==========================================
    // SETUP
    // ==========================================

    @BeforeEach
    void setUp() {

        lenient().when(
                userRepository.findById(USER_ID)).thenReturn(Optional.of(actor));

        lenient().when(actor.isEnabled())
                .thenReturn(true);

        lenient().when(actor.getId())
                .thenReturn(USER_ID);

        lenient().when(actor.getRole())
                .thenReturn(Role.PROJECT_MANAGER);

        lenient().when(
                projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));

        lenient().when(project.getStatus())
                .thenReturn(ProjectStatus.ACTIVE);

        lenient().when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                USER_ID))
                .thenReturn(true);

        lenient().when(
                releaseRepository.findByIdAndProject_Id(
                        RELEASE_ID,
                        PROJECT_ID))
                .thenReturn(Optional.of(release));

        lenient().when(release.getId())
                .thenReturn(RELEASE_ID);

        lenient().when(release.getStatus())
                .thenReturn(ReleaseStatus.IN_PROGRESS);
    }

    // ==========================================
    // HELPERS
    // ==========================================

    private ReleaseReadinessResponse read() {

        return service.getReleaseReadiness(
                PROJECT_ID,
                RELEASE_ID,
                USER_ID);
    }

    private void setCounts(
            long total,
            long blocked) {

        when(
                releaseDefectRepository
                        .countByRelease_Id(RELEASE_ID))
                .thenReturn(total);

        when(
                releaseRepository.countUnreadyDefects(
                        RELEASE_ID,
                        READY_STATUSES))
                .thenReturn(blocked);
    }

    private void assertHttpStatus(
            HttpStatus expected,
            Executable operation) {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                operation);

        assertEquals(
                expected,
                exception.getStatusCode());
    }

    // ==========================================
    // GROUP 1 — READINESS CALCULATIONS
    // ==========================================

    @Test
    void allReadyDefectsAllowFinalization() {

        setCounts(3L, 0L);

        ReleaseReadinessResponse result = read();

        assertEquals(PROJECT_ID, result.projectId());
        assertEquals(RELEASE_ID, result.releaseId());

        assertEquals(
                ReleaseStatus.IN_PROGRESS,
                result.releaseStatus());

        assertEquals(3L, result.totalLinkedDefects());
        assertEquals(3L, result.readyDefects());
        assertEquals(0L, result.blockingDefects());

        assertTrue(result.qualityGatePassed());
        assertTrue(result.eligibleForFinalization());

        verify(releaseRepository)
                .countUnreadyDefects(
                        RELEASE_ID,
                        READY_STATUSES);
    }

    @Test
    void oneBlockingDefectPreventsFinalization() {

        setCounts(5L, 1L);

        ReleaseReadinessResponse result = read();

        assertEquals(5L, result.totalLinkedDefects());
        assertEquals(4L, result.readyDefects());
        assertEquals(1L, result.blockingDefects());

        assertFalse(result.qualityGatePassed());
        assertFalse(result.eligibleForFinalization());
    }

    @Test
    void allBlockingDefectsPreventFinalization() {

        setCounts(4L, 4L);

        ReleaseReadinessResponse result = read();

        assertEquals(0L, result.readyDefects());
        assertEquals(4L, result.blockingDefects());

        assertFalse(result.qualityGatePassed());
        assertFalse(result.eligibleForFinalization());
    }

    @Test
    void emptyInProgressReleaseIsEligible() {

        ReleaseReadinessResponse result = read();

        assertEquals(0L, result.totalLinkedDefects());
        assertEquals(0L, result.readyDefects());
        assertEquals(0L, result.blockingDefects());

        assertTrue(result.qualityGatePassed());
        assertTrue(result.eligibleForFinalization());
    }

    // ==========================================
    // GROUP 2 — RELEASE LIFECYCLE STATES
    // ==========================================

    @Test
    void draftReleaseIsNotEligible() {

        when(release.getStatus())
                .thenReturn(ReleaseStatus.DRAFT);

        ReleaseReadinessResponse result = read();

        assertTrue(result.qualityGatePassed());
        assertFalse(result.eligibleForFinalization());
    }

    @Test
    void plannedReleaseIsNotEligible() {

        when(release.getStatus())
                .thenReturn(ReleaseStatus.PLANNED);

        ReleaseReadinessResponse result = read();

        assertTrue(result.qualityGatePassed());
        assertFalse(result.eligibleForFinalization());
    }

    @Test
    void releasedReleaseIsNotEligible() {

        when(release.getStatus())
                .thenReturn(ReleaseStatus.RELEASED);

        ReleaseReadinessResponse result = read();

        assertTrue(result.qualityGatePassed());
        assertFalse(result.eligibleForFinalization());
    }

    @Test
    void cancelledReleaseIsNotEligible() {

        when(release.getStatus())
                .thenReturn(ReleaseStatus.CANCELLED);

        ReleaseReadinessResponse result = read();

        assertTrue(result.qualityGatePassed());
        assertFalse(result.eligibleForFinalization());
    }

    @Test
    void archivedProjectIsNotEligible() {

        when(project.getStatus())
                .thenReturn(ProjectStatus.ARCHIVED);

        ReleaseReadinessResponse result = read();

        assertTrue(result.qualityGatePassed());
        assertFalse(result.eligibleForFinalization());
    }

    // ==========================================
    // GROUP 3 — AUTHORIZATION
    // ==========================================

    @Test
    void developerCanReadReleaseReadiness() {

        when(actor.getRole())
                .thenReturn(Role.DEVELOPER);

        ReleaseReadinessResponse result = read();

        assertNotNull(result);
        assertEquals(RELEASE_ID, result.releaseId());
    }

    @Test
    void administratorCanReadWithoutMembership() {

        when(actor.getRole())
                .thenReturn(Role.ADMIN);

        ReleaseReadinessResponse result = read();

        assertNotNull(result);

        verify(
                projectMemberRepository,
                never()).existsByProject_IdAndUser_IdAndActiveTrue(
                        any(),
                        any());
    }

    @Test
    void nonMemberCannotReadReadiness() {

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                USER_ID))
                .thenReturn(false);

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                this::read);

        verify(
                releaseDefectRepository,
                never()).countByRelease_Id(any());
    }

    @Test
    void disabledUserCannotReadReadiness() {

        when(actor.isEnabled())
                .thenReturn(false);

        assertHttpStatus(
                HttpStatus.UNAUTHORIZED,
                this::read);
    }

    // ==========================================
    // GROUP 4 — INVALID INPUTS
    // ==========================================

    @Test
    void missingProjectReturns404() {

        when(
                projectRepository.findById(PROJECT_ID)).thenReturn(Optional.empty());

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                this::read);
    }

    @Test
    void missingReleaseReturns404() {

        when(
                releaseRepository.findByIdAndProject_Id(
                        RELEASE_ID,
                        PROJECT_ID))
                .thenReturn(Optional.empty());

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                this::read);
    }

    @Test
    void invalidAuthenticatedUserIdReturns401() {

        assertHttpStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.getReleaseReadiness(
                        PROJECT_ID,
                        RELEASE_ID,
                        0L));
    }

    @Test
    void invalidReleaseIdReturns404() {

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                () -> service.getReleaseReadiness(
                        PROJECT_ID,
                        0L,
                        USER_ID));
    }
}
