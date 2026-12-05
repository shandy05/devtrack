
package com.devtrack.service;

import com.devtrack.dto.release.ReleaseBlockingDefectResponse;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectRelease;

import com.devtrack.enums.DefectPriority;
import com.devtrack.enums.DefectStatus;
import com.devtrack.enums.Role;

import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectReleaseRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.ReleaseBlockingDefectRepository;
import com.devtrack.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReleaseBlockingDefectServiceTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long RELEASE_ID = 1L;
    private static final Long USER_ID = 2L;

    private static final Set<DefectStatus> READY = Set.of(
            DefectStatus.VERIFIED,
            DefectStatus.CLOSED,
            DefectStatus.REJECTED);

    @Mock
    private ReleaseBlockingDefectRepository blockerRepository;

    @Mock
    private ProjectReleaseRepository releaseRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private ProjectMemberRepository memberRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AppUser actor;

    @Mock
    private Project project;

    @Mock
    private ProjectRelease release;

    @InjectMocks
    private ReleaseBlockingDefectService service;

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

        lenient().when(
                memberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                USER_ID))
                .thenReturn(true);

        lenient().when(
                releaseRepository.findByIdAndProject_Id(
                        RELEASE_ID,
                        PROJECT_ID))
                .thenReturn(Optional.of(release));
    }

    // ==========================================
    // HELPERS
    // ==========================================

    private Page<ReleaseBlockingDefectResponse> read(
            int page,
            int size) {

        return service.getBlockingDefects(
                PROJECT_ID,
                RELEASE_ID,
                page,
                size,
                USER_ID);
    }

    private ReleaseBlockingDefectResponse sample() {

        return new ReleaseBlockingDefectResponse(
                312L,
                "Login validation defect",
                DefectStatus.IN_PROGRESS,
                DefectPriority.HIGH,
                1L,
                "DevTrack Developer",
                OffsetDateTime.parse(
                        "2026-12-03T20:11:55Z"));
    }

    private void stubPage(
            int page,
            int size,
            Page<ReleaseBlockingDefectResponse> result) {

        when(
                blockerRepository.findBlockingDefects(
                        RELEASE_ID,
                        READY,
                        PageRequest.of(page, size)))
                .thenReturn(result);
    }

    private void assertStatus(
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
    // TEST 1 — RETURN BLOCKER DETAILS
    // ==========================================

    @Test
    void returnsBlockingDefectsAndMetadata() {

        stubPage(
                0,
                10,
                new PageImpl<>(
                        List.of(sample()),
                        PageRequest.of(0, 10),
                        1));

        Page<ReleaseBlockingDefectResponse> result = read(0, 10);

        assertEquals(1, result.getTotalElements());

        ReleaseBlockingDefectResponse item = result.getContent().get(0);

        assertEquals(312L, item.defectId());

        assertEquals(
                "Login validation defect",
                item.title());

        assertEquals(
                DefectStatus.IN_PROGRESS,
                item.status());

        assertEquals(
                DefectPriority.HIGH,
                item.priority());

        assertEquals(1L, item.assignedToId());

        assertEquals(
                "DevTrack Developer",
                item.assignedToName());

        verify(blockerRepository)
                .findBlockingDefects(
                        RELEASE_ID,
                        READY,
                        PageRequest.of(0, 10));
    }

    // ==========================================
    // TEST 2 — EMPTY RESULT
    // ==========================================

    @Test
    void emptyResultHasZeroElements() {

        stubPage(
                0,
                10,
                Page.empty(PageRequest.of(0, 10)));

        Page<ReleaseBlockingDefectResponse> result = read(0, 10);

        assertTrue(result.isEmpty());
        assertEquals(0, result.getTotalElements());
    }

    // ==========================================
    // TEST 3 — DEVELOPER READ ACCESS
    // ==========================================

    @Test
    void developerMayReadBlockers() {

        when(actor.getRole())
                .thenReturn(Role.DEVELOPER);

        stubPage(
                0,
                10,
                Page.empty(PageRequest.of(0, 10)));

        assertDoesNotThrow(
                () -> read(0, 10));
    }

    // ==========================================
    // TEST 4 — ADMIN READ ACCESS
    // ==========================================

    @Test
    void administratorMayReadWithoutMembership() {

        when(actor.getRole())
                .thenReturn(Role.ADMIN);

        stubPage(
                0,
                10,
                Page.empty(PageRequest.of(0, 10)));

        assertDoesNotThrow(
                () -> read(0, 10));

        verify(
                memberRepository,
                never()).existsByProject_IdAndUser_IdAndActiveTrue(
                        any(),
                        any());
    }

    // ==========================================
    // TEST 5 — NONMEMBER ISOLATION
    // ==========================================

    @Test
    void nonMemberGetsNotFound() {

        when(
                memberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                USER_ID))
                .thenReturn(false);

        assertStatus(
                HttpStatus.NOT_FOUND,
                () -> read(0, 10));

        verifyNoInteractions(blockerRepository);
    }

    // ==========================================
    // TEST 6 — DISABLED USER
    // ==========================================

    @Test
    void disabledAccountGetsUnauthorized() {

        when(actor.isEnabled())
                .thenReturn(false);

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> read(0, 10));
    }

    // ==========================================
    // TEST 7 — DELETED USER
    // ==========================================

    @Test
    void deletedAccountGetsUnauthorized() {

        when(
                userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> read(0, 10));
    }

    // ==========================================
    // TEST 8 — MISSING PROJECT
    // ==========================================

    @Test
    void missingProjectGetsNotFound() {

        when(
                projectRepository.findById(PROJECT_ID)).thenReturn(Optional.empty());

        assertStatus(
                HttpStatus.NOT_FOUND,
                () -> read(0, 10));
    }

    // ==========================================
    // TEST 9 — INVALID PROJECT ID
    // ==========================================

    @Test
    void invalidProjectIdGetsNotFound() {

        assertStatus(
                HttpStatus.NOT_FOUND,
                () -> service.getBlockingDefects(
                        0L,
                        RELEASE_ID,
                        0,
                        10,
                        USER_ID));
    }

    // ==========================================
    // TEST 10 — MISSING RELEASE
    // ==========================================

    @Test
    void missingReleaseGetsNotFound() {

        when(
                releaseRepository.findByIdAndProject_Id(
                        RELEASE_ID,
                        PROJECT_ID))
                .thenReturn(Optional.empty());

        assertStatus(
                HttpStatus.NOT_FOUND,
                () -> read(0, 10));
    }

    // ==========================================
    // TEST 11 — INVALID RELEASE ID
    // ==========================================

    @Test
    void invalidReleaseIdGetsNotFound() {

        assertStatus(
                HttpStatus.NOT_FOUND,
                () -> service.getBlockingDefects(
                        PROJECT_ID,
                        0L,
                        0,
                        10,
                        USER_ID));
    }

    // ==========================================
    // TEST 12 — NEGATIVE PAGE
    // ==========================================

    @Test
    void negativePageGetsBadRequest() {

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> read(-1, 10));
    }

    // ==========================================
    // TEST 13 — ZERO PAGE SIZE
    // ==========================================

    @Test
    void zeroPageSizeGetsBadRequest() {

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> read(0, 0));
    }

    // ==========================================
    // TEST 14 — EXCESSIVE PAGE SIZE
    // ==========================================

    @Test
    void excessivePageSizeGetsBadRequest() {

        assertStatus(
                HttpStatus.BAD_REQUEST,
                () -> read(0, 101));
    }

    // ==========================================
    // TEST 15 — MISSING AUTHENTICATED USER
    // ==========================================

    @Test
    void nullUserIdGetsUnauthorized() {

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                () -> service.getBlockingDefects(
                        PROJECT_ID,
                        RELEASE_ID,
                        0,
                        10,
                        null));
    }

    // ==========================================
    // TEST 16 — SECOND PAGE PASSED TO REPOSITORY
    // ==========================================

    @Test
    void requestsSecondPageCorrectly() {

        stubPage(
                1,
                1,
                Page.empty(PageRequest.of(1, 1)));

        Page<ReleaseBlockingDefectResponse> result = read(1, 1);

        assertTrue(result.isEmpty());

        verify(blockerRepository)
                .findBlockingDefects(
                        RELEASE_ID,
                        READY,
                        PageRequest.of(1, 1));
    }
}
