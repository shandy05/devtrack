
package com.devtrack.service;

import com.devtrack.dto.release.LinkDefectToReleaseRequest;
import com.devtrack.dto.release.ReleaseDefectResponse;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Defect;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectRelease;
import com.devtrack.entity.ReleaseDefect;

import com.devtrack.enums.ProjectStatus;
import com.devtrack.enums.ReleaseStatus;
import com.devtrack.enums.Role;

import com.devtrack.repository.DefectRepository;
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

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReleaseDefectServiceTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long RELEASE_ID = 1L;
    private static final Long DEFECT_ID = 312L;
    private static final Long ACTOR_ID = 2L;
    private static final Long LINK_ID = 100L;

    private static final OffsetDateTime LINKED_AT = OffsetDateTime.parse("2026-12-03T20:10:00Z");

    // ==========================================
    // MOCKED REPOSITORIES
    // ==========================================

    @Mock
    private ReleaseDefectRepository releaseDefectRepository;

    @Mock
    private ProjectReleaseRepository releaseRepository;

    @Mock
    private DefectRepository defectRepository;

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

    @Mock
    private ProjectRelease release;

    @Mock
    private Defect defect;

    // ==========================================
    // SERVICE UNDER TEST
    // ==========================================

    @InjectMocks
    private ReleaseDefectService service;

    // ==========================================
    // COMMON TEST FIXTURES
    // ==========================================

    @BeforeEach
    void setUp() {

        // Lenient stubbing keeps the shared fixture
        // valid for early-exit authorization tests.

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

        lenient().when(
                releaseRepository.findByIdAndProject_Id(
                        RELEASE_ID,
                        PROJECT_ID))
                .thenReturn(Optional.of(release));

        lenient().when(release.getId())
                .thenReturn(RELEASE_ID);

        lenient().when(release.getStatus())
                .thenReturn(ReleaseStatus.DRAFT);

        lenient().when(
                defectRepository.findById(DEFECT_ID)).thenReturn(Optional.of(defect));

        lenient().when(defect.getId())
                .thenReturn(DEFECT_ID);

        lenient().when(defect.getProject())
                .thenReturn(project);
    }

    // ==========================================
    // HELPERS
    // ==========================================

    private LinkDefectToReleaseRequest request() {
        return new LinkDefectToReleaseRequest(DEFECT_ID);
    }

    private ReleaseDefectResponse link() {
        return service.linkDefect(
                PROJECT_ID,
                RELEASE_ID,
                request(),
                ACTOR_ID);
    }

    private Page<ReleaseDefectResponse> list(
            int page,
            int size) {
        return service.getReleaseDefects(
                PROJECT_ID,
                RELEASE_ID,
                page,
                size,
                ACTOR_ID);
    }

    private void unlink() {
        service.unlinkDefect(
                PROJECT_ID,
                RELEASE_ID,
                DEFECT_ID,
                ACTOR_ID);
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

    private ReleaseDefect association() {

        ReleaseDefect association = new ReleaseDefect();

        association.setRelease(release);
        association.setDefect(defect);
        association.setLinkedBy(actor);

        ReflectionTestUtils.setField(
                association,
                "id",
                LINK_ID);

        ReflectionTestUtils.setField(
                association,
                "linkedAt",
                LINKED_AT);

        return association;
    }

    private void mockSuccessfulInsert() {

        when(
                releaseDefectRepository.saveAndFlush(
                        any(ReleaseDefect.class)))
                .thenAnswer(invocation -> {

                    ReleaseDefect saved = invocation.getArgument(0);

                    ReflectionTestUtils.setField(
                            saved,
                            "id",
                            LINK_ID);

                    ReflectionTestUtils.setField(
                            saved,
                            "linkedAt",
                            LINKED_AT);

                    return saved;
                });
    }

    // ==========================================
    // GROUP 1 — LINK DEFECT TESTS
    // ==========================================

    @Test
    void linkDefectPersistsAssociationAndMapsResponse() {

        mockSuccessfulInsert();

        ReleaseDefectResponse result = link();

        assertEquals(LINK_ID, result.id());
        assertEquals(RELEASE_ID, result.releaseId());
        assertEquals(DEFECT_ID, result.defectId());
        assertEquals(ACTOR_ID, result.linkedById());

        assertEquals(
                "DevTrack Project Manager",
                result.linkedByName());

        assertEquals(LINKED_AT, result.linkedAt());

        verify(releaseDefectRepository)
                .saveAndFlush(
                        argThat(association -> association.getRelease() == release
                                && association.getDefect() == defect
                                && association.getLinkedBy() == actor));
    }

    @Test
    void administratorCanLinkWithoutProjectMembership() {

        when(actor.getRole())
                .thenReturn(Role.ADMIN);

        mockSuccessfulInsert();

        ReleaseDefectResponse result = link();

        assertEquals(DEFECT_ID, result.defectId());

        verify(
                projectMemberRepository,
                never()).existsByProject_IdAndUser_IdAndActiveTrue(
                        any(),
                        any());
    }

    @Test
    void developerCannotLinkDefect() {

        when(actor.getRole())
                .thenReturn(Role.DEVELOPER);

        assertHttpStatus(
                HttpStatus.FORBIDDEN,
                this::link);

        verify(
                releaseDefectRepository,
                never()).saveAndFlush(any());
    }

    @Test
    void nonMemberCannotLinkDefect() {

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                ACTOR_ID))
                .thenReturn(false);

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                this::link);

        verify(
                releaseDefectRepository,
                never()).saveAndFlush(any());
    }

    @Test
    void disabledUserCannotLinkDefect() {

        when(actor.isEnabled())
                .thenReturn(false);

        assertHttpStatus(
                HttpStatus.UNAUTHORIZED,
                this::link);
    }

    @Test
    void archivedProjectRejectsLinking() {

        when(project.getStatus())
                .thenReturn(ProjectStatus.ARCHIVED);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                this::link);
    }

    @Test
    void invalidDefectIdReturnsBadRequest() {

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> service.linkDefect(
                        PROJECT_ID,
                        RELEASE_ID,
                        new LinkDefectToReleaseRequest(0L),
                        ACTOR_ID));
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
                this::link);
    }

    @Test
    void releasedReleaseCannotAcceptNewDefect() {

        when(release.getStatus())
                .thenReturn(ReleaseStatus.RELEASED);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                this::link);
    }

    @Test
    void cancelledReleaseCannotAcceptNewDefect() {

        when(release.getStatus())
                .thenReturn(ReleaseStatus.CANCELLED);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                this::link);
    }

    @Test
    void missingDefectReturnsNotFound() {

        when(
                defectRepository.findById(DEFECT_ID)).thenReturn(Optional.empty());

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                this::link);
    }

    @Test
    void defectFromAnotherProjectCannotBeLinked() {

        Project otherProject = mock(Project.class);

        when(otherProject.getId())
                .thenReturn(99L);

        when(defect.getProject())
                .thenReturn(otherProject);

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                this::link);

        verify(
                releaseDefectRepository,
                never()).saveAndFlush(any());
    }

    @Test
    void duplicateAssociationReturnsConflict() {

        when(
                releaseDefectRepository
                        .existsByRelease_IdAndDefect_Id(
                                RELEASE_ID,
                                DEFECT_ID))
                .thenReturn(true);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                this::link);
    }

    @Test
    void databaseConstraintViolationReturnsConflict() {

        when(
                releaseDefectRepository.saveAndFlush(
                        any(ReleaseDefect.class)))
                .thenThrow(
                        new DataIntegrityViolationException(
                                "Duplicate association"));

        assertHttpStatus(
                HttpStatus.CONFLICT,
                this::link);
    }

    // ==========================================
    // GROUP 2 — LIST ASSOCIATIONS
    // ==========================================

    @Test
    void listReturnsMappedAssociationPage() {

        ReleaseDefect stored = association();

        when(
                releaseDefectRepository
                        .findByRelease_IdOrderByLinkedAtDescIdDesc(
                                RELEASE_ID,
                                PageRequest.of(0, 10)))
                .thenReturn(
                        new PageImpl<>(
                                List.of(stored),
                                PageRequest.of(0, 10),
                                1));

        Page<ReleaseDefectResponse> result = list(0, 10);

        assertEquals(1, result.getTotalElements());
        assertEquals(1, result.getContent().size());

        ReleaseDefectResponse item = result.getContent().get(0);

        assertEquals(LINK_ID, item.id());
        assertEquals(RELEASE_ID, item.releaseId());
        assertEquals(DEFECT_ID, item.defectId());
        assertEquals(ACTOR_ID, item.linkedById());
    }

    @Test
    void listReturnsEmptyPageWhenNoLinksExist() {

        when(
                releaseDefectRepository
                        .findByRelease_IdOrderByLinkedAtDescIdDesc(
                                RELEASE_ID,
                                PageRequest.of(0, 10)))
                .thenReturn(
                        Page.empty(PageRequest.of(0, 10)));

        Page<ReleaseDefectResponse> result = list(0, 10);

        assertTrue(result.isEmpty());
        assertEquals(0, result.getTotalElements());
    }

    @Test
    void developerCanListReleaseDefects() {

        when(actor.getRole())
                .thenReturn(Role.DEVELOPER);

        when(
                releaseDefectRepository
                        .findByRelease_IdOrderByLinkedAtDescIdDesc(
                                RELEASE_ID,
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
    void pageSizeAboveMaximumIsRejected() {

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> list(0, 101));
    }

    @Test
    void listRequiresExistingRelease() {

        when(
                releaseRepository.findByIdAndProject_Id(
                        RELEASE_ID,
                        PROJECT_ID))
                .thenReturn(Optional.empty());

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                () -> list(0, 10));
    }

    // ==========================================
    // GROUP 3 — UNLINK DEFECT TESTS
    // ==========================================

    @Test
    void unlinkDeletesAssociationAndFlushes() {

        ReleaseDefect existing = association();

        when(
                releaseDefectRepository
                        .findByRelease_IdAndDefect_Id(
                                RELEASE_ID,
                                DEFECT_ID))
                .thenReturn(Optional.of(existing));

        assertDoesNotThrow(this::unlink);

        verify(releaseDefectRepository)
                .delete(existing);

        verify(releaseDefectRepository)
                .flush();

        verify(
                defectRepository,
                never()).delete(any(Defect.class));

        verify(
                releaseRepository,
                never()).delete(any(ProjectRelease.class));
    }

    @Test
    void unlinkMissingAssociationReturnsNotFound() {

        when(
                releaseDefectRepository
                        .findByRelease_IdAndDefect_Id(
                                RELEASE_ID,
                                DEFECT_ID))
                .thenReturn(Optional.empty());

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                this::unlink);

        verify(
                releaseDefectRepository,
                never()).flush();
    }

    @Test
    void developerCannotUnlinkDefect() {

        when(actor.getRole())
                .thenReturn(Role.DEVELOPER);

        assertHttpStatus(
                HttpStatus.FORBIDDEN,
                this::unlink);

        verify(
                releaseDefectRepository,
                never()).flush();
    }

    @Test
    void releasedReleaseCannotBeUnlinked() {

        when(release.getStatus())
                .thenReturn(ReleaseStatus.RELEASED);

        assertHttpStatus(
                HttpStatus.CONFLICT,
                this::unlink);
    }

    @Test
    void concurrentUnlinkFailureReturnsConflict() {

        ReleaseDefect existing = association();

        when(
                releaseDefectRepository
                        .findByRelease_IdAndDefect_Id(
                                RELEASE_ID,
                                DEFECT_ID))
                .thenReturn(Optional.of(existing));

        doThrow(
                new OptimisticLockingFailureException(
                        "Concurrent association modification"))
                .when(releaseDefectRepository).flush();

        assertHttpStatus(
                HttpStatus.CONFLICT,
                this::unlink);

        verify(releaseDefectRepository)
                .delete(existing);
    }
}
