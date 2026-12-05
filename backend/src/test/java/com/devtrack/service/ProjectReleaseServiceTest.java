
package com.devtrack.service;

import com.devtrack.dto.release.ChangeReleaseStatusRequest;
import com.devtrack.dto.release.CreateProjectReleaseRequest;
import com.devtrack.dto.release.ProjectReleaseResponse;
import com.devtrack.dto.release.UpdateProjectReleaseRequest;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectRelease;

import com.devtrack.enums.ProjectStatus;
import com.devtrack.enums.ReleaseStatus;
import com.devtrack.enums.Role;

import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectReleaseRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectReleaseServiceTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long RELEASE_ID = 1L;
    private static final Long ACTOR_ID = 2L;

    private static final OffsetDateTime FUTURE_DATE = OffsetDateTime.parse("2099-01-20T10:00:00Z");

    private static final OffsetDateTime OTHER_FUTURE_DATE = OffsetDateTime.parse("2099-02-20T10:00:00Z");

    private static final OffsetDateTime PAST_DATE = OffsetDateTime.parse("2000-01-20T10:00:00Z");

    // ==========================================
    // MOCKED REPOSITORIES
    // ==========================================

    @Mock
    private ProjectReleaseRepository releaseRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private ProjectMemberRepository projectMemberRepository;

    @Mock
    private UserRepository userRepository;

    // ==========================================
    // MOCKED ENTITIES
    // ==========================================

    @Mock
    private AppUser actor;

    @Mock
    private Project project;

    // ==========================================
    // SERVICE
    // ==========================================

    @InjectMocks
    private ProjectReleaseService service;

    private ProjectRelease release;

    // ==========================================
    // COMMON FIXTURES
    // ==========================================

    @BeforeEach
    void setUp() {

        lenient().when(
                userRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));

        lenient().when(actor.isEnabled())
                .thenReturn(true);

        lenient().when(actor.getId())
                .thenReturn(ACTOR_ID);

        lenient().when(actor.getRole())
                .thenReturn(Role.PROJECT_MANAGER);

        lenient().when(actor.getFullName())
                .thenReturn("DevTrack Project Manager");

        lenient().when(
                projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));

        lenient().when(project.getId())
                .thenReturn(PROJECT_ID);

        lenient().when(project.getStatus())
                .thenReturn(ProjectStatus.ACTIVE);

        lenient().when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                ACTOR_ID))
                .thenReturn(true);

        release = new ProjectRelease();

        release.setProject(project);
        release.setCreatedBy(actor);
        release.setName("DevTrack Version 1.0");
        release.setVersionLabel("1.0.0");
        release.setDescription("Initial release");
        release.setStatus(ReleaseStatus.DRAFT);
        release.setPlannedReleaseAt(FUTURE_DATE);
        release.setReleasedAt(null);

        ReflectionTestUtils.setField(
                release,
                "id",
                RELEASE_ID);

        ReflectionTestUtils.setField(
                release,
                "version",
                1L);

        ReflectionTestUtils.setField(
                release,
                "createdAt",
                OffsetDateTime.parse(
                        "2026-12-02T15:30:00Z"));

        ReflectionTestUtils.setField(
                release,
                "updatedAt",
                OffsetDateTime.parse(
                        "2026-12-02T15:30:00Z"));

        lenient().when(
                releaseRepository.findByIdAndProject_Id(
                        RELEASE_ID,
                        PROJECT_ID))
                .thenReturn(Optional.of(release));
    }

    // ==========================================
    // REQUEST HELPERS
    // ==========================================

    private CreateProjectReleaseRequest createRequest() {

        return new CreateProjectReleaseRequest(
                "  DevTrack Version 2.0  ",
                "  2.0.0  ",
                "  Second release  ",
                FUTURE_DATE);
    }

    private UpdateProjectReleaseRequest updateRequest(
            Long expectedVersion) {

        return new UpdateProjectReleaseRequest(
                "  DevTrack Release Candidate  ",
                "1.0.0",
                "  Updated release description  ",
                OTHER_FUTURE_DATE,
                expectedVersion);
    }

    private ChangeReleaseStatusRequest statusRequest(
            ReleaseStatus status,
            Long expectedVersion,
            OffsetDateTime plannedAt) {

        return new ChangeReleaseStatusRequest(
                status,
                expectedVersion,
                plannedAt);
    }

    // ==========================================
    // SERVICE CALL HELPERS
    // ==========================================

    private ProjectReleaseResponse create() {

        return service.createRelease(
                PROJECT_ID,
                createRequest(),
                ACTOR_ID);
    }

    private Page<ProjectReleaseResponse> list(
            int page,
            int size) {

        return service.getProjectReleases(
                PROJECT_ID,
                page,
                size,
                ACTOR_ID);
    }

    private ProjectReleaseResponse get() {

        return service.getReleaseById(
                PROJECT_ID,
                RELEASE_ID,
                ACTOR_ID);
    }

    private ProjectReleaseResponse update(
            Long expectedVersion) {

        return service.updateRelease(
                PROJECT_ID,
                RELEASE_ID,
                updateRequest(expectedVersion),
                ACTOR_ID);
    }

    private ProjectReleaseResponse changeStatus(
            ReleaseStatus target,
            Long expectedVersion,
            OffsetDateTime plannedAt) {

        return service.changeReleaseStatus(
                PROJECT_ID,
                RELEASE_ID,
                statusRequest(
                        target,
                        expectedVersion,
                        plannedAt),
                ACTOR_ID);
    }

    // ==========================================
    // ASSERTION HELPERS
    // ==========================================

    private void assertHttpStatus(
            HttpStatus expectedStatus,
            Executable operation) {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                operation);

        assertEquals(
                expectedStatus,
                exception.getStatusCode());
    }

    // ==========================================
    // MOCK JPA PERSISTENCE
    // ==========================================
    //
    // Mockito does not execute Hibernate.
    //
    // Simulate generated IDs and @Version
    // updates so response mapping can be tested.
    // ==========================================

    private void mockSuccessfulSave() {

        when(
                releaseRepository.saveAndFlush(
                        any(ProjectRelease.class)))
                .thenAnswer(invocation -> {

                    ProjectRelease saved = invocation.getArgument(0);

                    if (saved.getId() == null) {

                        ReflectionTestUtils.setField(
                                saved,
                                "id",
                                100L);
                    }

                    Long currentVersion = saved.getVersion();

                    ReflectionTestUtils.setField(
                            saved,
                            "version",
                            currentVersion == null
                                    ? 0L
                                    : currentVersion + 1L);

                    return saved;
                });
    }

    // ==========================================
    // GROUP 1 - RELEASE CREATION
    // ==========================================

    @Test
    void createReleaseNormalizesMetadataAndStartsDraft() {

        mockSuccessfulSave();

        ProjectReleaseResponse result = create();

        assertEquals(100L, result.id());
        assertEquals(PROJECT_ID, result.projectId());

        assertEquals(
                "DevTrack Version 2.0",
                result.name());

        assertEquals("2.0.0", result.versionLabel());

        assertEquals(
                "Second release",
                result.description());

        assertEquals(
                ReleaseStatus.DRAFT,
                result.status());

        assertNull(result.releasedAt());

        assertEquals(0L, result.version());

        verify(releaseRepository).saveAndFlush(
                argThat(saved -> saved.getProject() == project
                        && saved.getCreatedBy() == actor
                        && saved.getStatus() == ReleaseStatus.DRAFT));
    }

    @Test
    void blankOptionalDescriptionBecomesNull() {

        mockSuccessfulSave();

        CreateProjectReleaseRequest request = new CreateProjectReleaseRequest(
                "Release Two",
                "2.0.0",
                "   ",
                null);

        ProjectReleaseResponse result = service.createRelease(
                PROJECT_ID,
                request,
                ACTOR_ID);

        assertNull(result.description());
        assertNull(result.plannedReleaseAt());
    }

    @Test
    void adminCanCreateWithoutProjectMembership() {

        when(actor.getRole())
                .thenReturn(Role.ADMIN);

        mockSuccessfulSave();

        assertDoesNotThrow(this::create);

        verify(
                projectMemberRepository,
                never()).existsByProject_IdAndUser_IdAndActiveTrue(
                        any(),
                        any());
    }

    @Test
    void developerCannotCreateRelease() {

        when(actor.getRole())
                .thenReturn(Role.DEVELOPER);

        assertHttpStatus(
                HttpStatus.FORBIDDEN,
                this::create);

        verify(
                releaseRepository,
                never()).saveAndFlush(any());
    }

    @Test
    void nonMemberCannotCreateRelease() {

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                ACTOR_ID))
                .thenReturn(false);

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                this::create);
    }

    @Test
    void disabledUserCannotCreateRelease() {

        when(actor.isEnabled())
                .thenReturn(false);

        assertHttpStatus(
                HttpStatus.UNAUTHORIZED,
                this::create);
    }

    @Test
    void missingProjectRejectsCreation() {

        when(
                projectRepository.findById(PROJECT_ID)).thenReturn(Optional.empty());

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                this::create);
    }

    @Test
    void archivedProjectRejectsCreation() {

        when(project.getStatus())
                .thenReturn(ProjectStatus.ARCHIVED);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                this::create);
    }

    @Test
    void blankReleaseNameIsRejected() {

        CreateProjectReleaseRequest request = new CreateProjectReleaseRequest(
                "   ",
                "2.0.0",
                null,
                FUTURE_DATE);

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> service.createRelease(
                        PROJECT_ID,
                        request,
                        ACTOR_ID));
    }

    @Test
    void duplicateVersionLabelReturnsConflict() {

        when(
                releaseRepository
                        .existsByProject_IdAndVersionLabel(
                                PROJECT_ID,
                                "2.0.0"))
                .thenReturn(true);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                this::create);
    }

    @Test
    void creationDatabaseConstraintReturnsConflict() {

        when(
                releaseRepository.saveAndFlush(
                        any(ProjectRelease.class)))
                .thenThrow(
                        new DataIntegrityViolationException(
                                "Duplicate version label"));

        assertHttpStatus(
                HttpStatus.CONFLICT,
                this::create);
    }

    // ==========================================
    // GROUP 2 - RELEASE LISTING
    // ==========================================

    @Test
    void listReturnsPaginatedReleases() {

        when(
                releaseRepository
                        .findByProject_IdOrderByCreatedAtDescIdDesc(
                                PROJECT_ID,
                                PageRequest.of(0, 10)))
                .thenReturn(
                        new PageImpl<>(
                                List.of(release),
                                PageRequest.of(0, 10),
                                1));

        Page<ProjectReleaseResponse> result = list(0, 10);

        assertEquals(1, result.getTotalElements());
        assertEquals(1, result.getContent().size());

        assertEquals(
                "DevTrack Version 1.0",
                result.getContent().get(0).name());
    }

    @Test
    void listReturnsEmptyPageWhenNoReleasesExist() {

        when(
                releaseRepository
                        .findByProject_IdOrderByCreatedAtDescIdDesc(
                                PROJECT_ID,
                                PageRequest.of(0, 10)))
                .thenReturn(
                        Page.empty(PageRequest.of(0, 10)));

        Page<ProjectReleaseResponse> result = list(0, 10);

        assertTrue(result.isEmpty());
        assertEquals(0, result.getTotalElements());
    }

    @Test
    void developerCanListProjectReleases() {

        when(actor.getRole())
                .thenReturn(Role.DEVELOPER);

        when(
                releaseRepository
                        .findByProject_IdOrderByCreatedAtDescIdDesc(
                                PROJECT_ID,
                                PageRequest.of(0, 10)))
                .thenReturn(
                        Page.empty(PageRequest.of(0, 10)));

        assertDoesNotThrow(() -> list(0, 10));
    }

    @Test
    void negativePageNumberIsRejected() {

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> list(-1, 10));
    }

    @Test
    void excessivePageSizeIsRejected() {

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> list(0, 101));
    }

    // ==========================================
    // GROUP 3 - GET RELEASE BY ID
    // ==========================================

    @Test
    void getReleaseByIdReturnsMappedResponse() {

        ProjectReleaseResponse result = get();

        assertEquals(RELEASE_ID, result.id());
        assertEquals(PROJECT_ID, result.projectId());

        assertEquals("1.0.0", result.versionLabel());
        assertEquals(ReleaseStatus.DRAFT, result.status());

        assertEquals(ACTOR_ID, result.createdById());

        assertEquals(
                "DevTrack Project Manager",
                result.createdByName());

        assertEquals(1L, result.version());
    }

    @Test
    void missingReleaseReturnsNotFound() {

        when(
                releaseRepository.findByIdAndProject_Id(
                        RELEASE_ID,
                        PROJECT_ID))
                .thenReturn(Optional.empty());

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                this::get);
    }

    @Test
    void invalidReleaseIdReturnsNotFound() {

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                () -> service.getReleaseById(
                        PROJECT_ID,
                        0L,
                        ACTOR_ID));
    }

    // ==========================================
    // GROUP 4 - RELEASE METADATA EDITING
    // ==========================================

    @Test
    void managerCanUpdateReleaseMetadata() {

        mockSuccessfulSave();

        ProjectReleaseResponse result = update(1L);

        assertEquals(
                "DevTrack Release Candidate",
                result.name());

        assertEquals(
                "Updated release description",
                result.description());

        assertEquals(
                OTHER_FUTURE_DATE,
                result.plannedReleaseAt());

        assertEquals(ReleaseStatus.DRAFT, result.status());

        // Mocked Hibernate version increment.

        assertEquals(2L, result.version());
    }

    @Test
    void staleMetadataUpdateReturnsConflict() {

        assertHttpStatus(
                HttpStatus.CONFLICT,
                () -> update(0L));

        verify(
                releaseRepository,
                never()).saveAndFlush(any());
    }

    @Test
    void developerCannotUpdateMetadata() {

        when(actor.getRole())
                .thenReturn(Role.DEVELOPER);

        assertHttpStatus(
                HttpStatus.FORBIDDEN,
                () -> update(1L));
    }

    @Test
    void inProgressReleaseMetadataIsNotEditable() {

        release.setStatus(
                ReleaseStatus.IN_PROGRESS);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                () -> update(1L));
    }

    @Test
    void plannedReleaseRequiresPlannedDate() {

        release.setStatus(ReleaseStatus.PLANNED);

        UpdateProjectReleaseRequest request = new UpdateProjectReleaseRequest(
                "Planned Release",
                "1.0.0",
                null,
                null,
                1L);

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> service.updateRelease(
                        PROJECT_ID,
                        RELEASE_ID,
                        request,
                        ACTOR_ID));
    }

    @Test
    void updatingToDuplicateVersionReturnsConflict() {

        UpdateProjectReleaseRequest request = new UpdateProjectReleaseRequest(
                "Updated Release",
                "2.0.0",
                null,
                FUTURE_DATE,
                1L);

        when(
                releaseRepository
                        .existsByProject_IdAndVersionLabel(
                                PROJECT_ID,
                                "2.0.0"))
                .thenReturn(true);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                () -> service.updateRelease(
                        PROJECT_ID,
                        RELEASE_ID,
                        request,
                        ACTOR_ID));
    }

    @Test
    void retainingExistingVersionLabelIsAllowed() {

        mockSuccessfulSave();

        ProjectReleaseResponse result = update(1L);

        assertEquals("1.0.0", result.versionLabel());

        verify(
                releaseRepository,
                never()).existsByProject_IdAndVersionLabel(
                        any(),
                        any());
    }

    @Test
    void optimisticLockFailureReturnsConflict() {

        when(
                releaseRepository.saveAndFlush(
                        any(ProjectRelease.class)))
                .thenThrow(
                        new OptimisticLockingFailureException(
                                "Concurrent release update"));

        assertHttpStatus(
                HttpStatus.CONFLICT,
                () -> update(1L));
    }

    @Test
    void negativeExpectedVersionIsRejected() {

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> update(-1L));
    }

    // ==========================================
    // GROUP 5 - RELEASE LIFECYCLE
    // ==========================================

    @Test
    void draftCanTransitionToPlanned() {

        mockSuccessfulSave();

        ProjectReleaseResponse result = changeStatus(
                ReleaseStatus.PLANNED,
                1L,
                OTHER_FUTURE_DATE);

        assertEquals(
                ReleaseStatus.PLANNED,
                result.status());

        assertEquals(
                OTHER_FUTURE_DATE,
                result.plannedReleaseAt());

        assertNull(result.releasedAt());
        assertEquals(2L, result.version());
    }

    @Test
    void planningCanReuseExistingFutureDate() {

        mockSuccessfulSave();

        ProjectReleaseResponse result = changeStatus(
                ReleaseStatus.PLANNED,
                1L,
                null);

        assertEquals(
                FUTURE_DATE,
                result.plannedReleaseAt());

        assertEquals(
                ReleaseStatus.PLANNED,
                result.status());
    }

    @Test
    void planningWithoutDateIsRejected() {

        release.setPlannedReleaseAt(null);

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> changeStatus(
                        ReleaseStatus.PLANNED,
                        1L,
                        null));
    }

    @Test
    void planningWithPastDateIsRejected() {

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> changeStatus(
                        ReleaseStatus.PLANNED,
                        1L,
                        PAST_DATE));
    }

    @Test
    void plannedCanTransitionToInProgress() {

        release.setStatus(ReleaseStatus.PLANNED);

        mockSuccessfulSave();

        ProjectReleaseResponse result = changeStatus(
                ReleaseStatus.IN_PROGRESS,
                1L,
                null);

        assertEquals(
                ReleaseStatus.IN_PROGRESS,
                result.status());

        assertNull(result.releasedAt());
        assertEquals(2L, result.version());
    }

    @Test
    void inProgressCanTransitionToReleased() {

        release.setStatus(ReleaseStatus.IN_PROGRESS);

        mockSuccessfulSave();

        Instant before = Instant.now();

        ProjectReleaseResponse result = changeStatus(
                ReleaseStatus.RELEASED,
                1L,
                null);

        Instant after = Instant.now();

        assertEquals(
                ReleaseStatus.RELEASED,
                result.status());

        assertNotNull(result.releasedAt());

        Instant releasedAt = result.releasedAt().toInstant();

        assertFalse(releasedAt.isBefore(before));
        assertFalse(releasedAt.isAfter(after));

        assertEquals(2L, result.version());
    }

    @Test
    void draftCanBeCancelled() {

        mockSuccessfulSave();

        ProjectReleaseResponse result = changeStatus(
                ReleaseStatus.CANCELLED,
                1L,
                null);

        assertEquals(
                ReleaseStatus.CANCELLED,
                result.status());

        assertNull(result.releasedAt());
    }

    @Test
    void releasedStateIsTerminal() {

        release.setStatus(ReleaseStatus.RELEASED);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                () -> changeStatus(
                        ReleaseStatus.DRAFT,
                        1L,
                        null));
    }

    @Test
    void cancelledStateIsTerminal() {

        release.setStatus(ReleaseStatus.CANCELLED);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                () -> changeStatus(
                        ReleaseStatus.PLANNED,
                        1L,
                        FUTURE_DATE));
    }

    @Test
    void draftCannotSkipDirectlyToReleased() {

        assertHttpStatus(
                HttpStatus.CONFLICT,
                () -> changeStatus(
                        ReleaseStatus.RELEASED,
                        1L,
                        null));
    }

    @Test
    void staleLifecycleVersionReturnsConflict() {

        assertHttpStatus(
                HttpStatus.CONFLICT,
                () -> changeStatus(
                        ReleaseStatus.PLANNED,
                        0L,
                        FUTURE_DATE));
    }

    @Test
    void developerCannotChangeReleaseStatus() {

        when(actor.getRole())
                .thenReturn(Role.DEVELOPER);

        assertHttpStatus(
                HttpStatus.FORBIDDEN,
                () -> changeStatus(
                        ReleaseStatus.PLANNED,
                        1L,
                        FUTURE_DATE));
    }

    @Test
    void unexpectedPlanningDateIsRejected() {

        release.setStatus(ReleaseStatus.PLANNED);

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> changeStatus(
                        ReleaseStatus.IN_PROGRESS,
                        1L,
                        OTHER_FUTURE_DATE));
    }
}
