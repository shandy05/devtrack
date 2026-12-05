
package com.devtrack.service;

import com.devtrack.dto.defect.DefectActivityResponse;
import com.devtrack.entity.AppUser;
import com.devtrack.entity.Defect;
import com.devtrack.entity.DefectActivityHistory;
import com.devtrack.entity.Project;
import com.devtrack.enums.DefectActivityType;
import com.devtrack.enums.DefectStatus;
import com.devtrack.enums.ProjectStatus;
import com.devtrack.enums.Role;
import com.devtrack.repository.DefectActivityHistoryRepository;
import com.devtrack.repository.DefectRepository;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DefectActivityHistoryServiceTest {

    @Mock
    private DefectActivityHistoryRepository activityRepository;

    @Mock
    private DefectRepository defectRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private ProjectMemberRepository memberRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private DefectActivityHistoryService activityService;

    private static final Long PROJECT_ID = 1L;
    private static final Long DEFECT_ID = 312L;
    private static final Long USER_ID = 10L;

    // ==========================================
    // TEST DATA HELPERS
    // ==========================================

    private AppUser user(Long id, Role role) {

        AppUser result = new AppUser();

        ReflectionTestUtils.setField(
                result, "id", id);

        result.setFullName("Test User " + id);
        result.setEmail("user" + id + "@example.com");
        result.setRole(role);
        result.setEnabled(true);

        return result;
    }

    private Project project(
            Long id,
            ProjectStatus status) {

        Project result = new Project();

        ReflectionTestUtils.setField(
                result, "id", id);

        result.setProjectKey("DVT");
        result.setName("DevTrack Project");
        result.setStatus(status);

        return result;
    }

    private Defect defect(Project project) {

        Defect result = new Defect();

        ReflectionTestUtils.setField(
                result, "id", DEFECT_ID);

        result.setProject(project);
        result.setStatus(DefectStatus.IN_PROGRESS);

        return result;
    }

    private void authenticate(Role role) {

        when(userRepository.findById(USER_ID))
                .thenReturn(
                        Optional.of(user(USER_ID, role)));
    }

    private Project allowProjectAccess(
            Role role,
            ProjectStatus status) {

        authenticate(role);

        Project result = project(
                PROJECT_ID,
                status);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(Optional.of(result));

        if (role != Role.ADMIN) {

            when(
                    memberRepository
                            .existsByProject_IdAndUser_IdAndActiveTrue(
                                    PROJECT_ID,
                                    USER_ID))
                    .thenReturn(true);
        }

        return result;
    }

    private Defect allowDefectAccess(Project project) {

        Defect result = defect(project);

        when(defectRepository.findById(DEFECT_ID))
                .thenReturn(Optional.of(result));

        return result;
    }

    private DefectActivityHistory activity(
            Defect defect) {

        DefectActivityHistory result = new DefectActivityHistory();

        ReflectionTestUtils.setField(
                result, "id", 77L);

        result.setDefect(defect);
        result.setActor(user(10L, Role.DEVELOPER));

        result.setEventType(
                DefectActivityType.STATUS_CHANGED);

        result.setOldStatus(DefectStatus.ASSIGNED);
        result.setNewStatus(DefectStatus.IN_PROGRESS);

        result.setOldAssignee(
                user(20L, Role.DEVELOPER));

        result.setNewAssignee(
                user(21L, Role.DEVELOPER));

        result.setOccurredAt(
                OffsetDateTime.parse(
                        "2026-12-02T07:52:27Z"));

        return result;
    }

    private Page<DefectActivityHistory> activityPage(
            Defect defect,
            int page,
            int size,
            long total) {

        return new PageImpl<>(
                List.of(activity(defect)),
                PageRequest.of(page, size),
                total);
    }

    private Page<DefectActivityResponse> read(
            int page,
            int size) {

        return activityService.getDefectActivities(
                PROJECT_ID,
                DEFECT_ID,
                page,
                size,
                USER_ID);
    }

    private void assertRejected(
            HttpStatus expectedStatus,
            Long projectId,
            Long defectId,
            int page,
            int size,
            Long actorId) {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> activityService.getDefectActivities(
                        projectId,
                        defectId,
                        page,
                        size,
                        actorId));

        assertEquals(
                expectedStatus,
                exception.getStatusCode());

        verifyNoInteractions(activityRepository);
    }

    // ==========================================
    // 1. ACTIVITY DTO MAPPING
    // ==========================================

    @Test
    void activeMemberCanReadActivityTimeline() {

        Project project = allowProjectAccess(
                Role.DEVELOPER,
                ProjectStatus.ACTIVE);

        Defect defect = allowDefectAccess(project);

        when(
                activityRepository
                        .findByDefect_IdOrderByOccurredAtDescIdDesc(
                                eq(DEFECT_ID),
                                any(PageRequest.class)))
                .thenReturn(
                        activityPage(defect, 0, 10, 1));

        Page<DefectActivityResponse> result = read(0, 10);

        assertEquals(1, result.getTotalElements());

        DefectActivityResponse response = result.getContent().get(0);

        assertEquals(77L, response.id());
        assertEquals(DEFECT_ID, response.defectId());

        assertEquals(USER_ID, response.actorId());
        assertEquals(
                "Test User 10",
                response.actorName());

        assertEquals(
                DefectActivityType.STATUS_CHANGED,
                response.eventType());

        assertEquals(
                DefectStatus.ASSIGNED,
                response.oldStatus());

        assertEquals(
                DefectStatus.IN_PROGRESS,
                response.newStatus());

        assertEquals(20L, response.oldAssigneeId());
        assertEquals(21L, response.newAssigneeId());

        assertEquals(
                "Test User 20",
                response.oldAssigneeName());

        assertEquals(
                "Test User 21",
                response.newAssigneeName());

        assertNotNull(response.occurredAt());
    }

    // ==========================================
    // 2. ARCHIVED PROJECT REMAINS READABLE
    // ==========================================

    @Test
    void activeMemberCanReadArchivedProjectHistory() {

        Project project = allowProjectAccess(
                Role.DEVELOPER,
                ProjectStatus.ARCHIVED);

        Defect defect = allowDefectAccess(project);

        when(
                activityRepository
                        .findByDefect_IdOrderByOccurredAtDescIdDesc(
                                eq(DEFECT_ID),
                                any(PageRequest.class)))
                .thenReturn(activityPage(defect, 0, 10, 1));

        assertEquals(
                1,
                read(0, 10).getTotalElements());
    }

    // ==========================================
    // 3. ADMINISTRATOR ACCESS
    // ==========================================

    @Test
    void administratorCanReadWithoutMembership() {

        Project project = allowProjectAccess(
                Role.ADMIN,
                ProjectStatus.ACTIVE);

        allowDefectAccess(project);

        when(
                activityRepository
                        .findByDefect_IdOrderByOccurredAtDescIdDesc(
                                eq(DEFECT_ID),
                                any(PageRequest.class)))
                .thenReturn(
                        Page.empty(PageRequest.of(0, 10)));

        assertTrue(read(0, 10).isEmpty());

        verifyNoInteractions(memberRepository);
    }

    // ==========================================
    // 4. EMPTY TIMELINE
    // ==========================================

    @Test
    void defectWithoutHistoryReturnsEmptyPage() {

        Project project = allowProjectAccess(
                Role.DEVELOPER,
                ProjectStatus.ACTIVE);

        allowDefectAccess(project);

        when(
                activityRepository
                        .findByDefect_IdOrderByOccurredAtDescIdDesc(
                                eq(DEFECT_ID),
                                any(PageRequest.class)))
                .thenReturn(
                        Page.empty(PageRequest.of(0, 10)));

        Page<DefectActivityResponse> result = read(0, 10);

        assertTrue(result.getContent().isEmpty());
        assertEquals(0, result.getTotalElements());
    }

    // ==========================================
    // 5. CUSTOM PAGINATION
    // ==========================================

    @Test
    void customPaginationIsPassedToRepository() {

        Project project = allowProjectAccess(
                Role.DEVELOPER,
                ProjectStatus.ACTIVE);

        Defect defect = allowDefectAccess(project);

        when(
                activityRepository
                        .findByDefect_IdOrderByOccurredAtDescIdDesc(
                                eq(DEFECT_ID),
                                any(PageRequest.class)))
                .thenReturn(
                        activityPage(defect, 1, 2, 3));

        Page<DefectActivityResponse> result = read(1, 2);

        assertEquals(1, result.getNumber());
        assertEquals(2, result.getSize());
        assertEquals(3, result.getTotalElements());

        verify(activityRepository)
                .findByDefect_IdOrderByOccurredAtDescIdDesc(
                        DEFECT_ID,
                        PageRequest.of(1, 2));
    }

    // ==========================================
    // 6. NULL USER ID
    // ==========================================

    @Test
    void nullAuthenticatedUserReturns401() {

        assertRejected(
                HttpStatus.UNAUTHORIZED,
                PROJECT_ID,
                DEFECT_ID,
                0,
                10,
                null);

        verifyNoInteractions(userRepository);
    }

    // ==========================================
    // 7. INVALID USER ID
    // ==========================================

    @Test
    void zeroAuthenticatedUserReturns401() {

        assertRejected(
                HttpStatus.UNAUTHORIZED,
                PROJECT_ID,
                DEFECT_ID,
                0,
                10,
                0L);

        verifyNoInteractions(userRepository);
    }

    // ==========================================
    // 8. UNKNOWN USER
    // ==========================================

    @Test
    void missingAuthenticatedUserReturns401() {

        when(userRepository.findById(USER_ID))
                .thenReturn(Optional.empty());

        assertRejected(
                HttpStatus.UNAUTHORIZED,
                PROJECT_ID,
                DEFECT_ID,
                0,
                10,
                USER_ID);
    }

    // ==========================================
    // 9. DISABLED USER
    // ==========================================

    @Test
    void disabledUserReturns401() {

        AppUser disabled = user(
                USER_ID,
                Role.DEVELOPER);

        disabled.setEnabled(false);

        when(userRepository.findById(USER_ID))
                .thenReturn(Optional.of(disabled));

        assertRejected(
                HttpStatus.UNAUTHORIZED,
                PROJECT_ID,
                DEFECT_ID,
                0,
                10,
                USER_ID);
    }

    // ==========================================
    // 10. INVALID PROJECT ID
    // ==========================================

    @Test
    void invalidProjectIdReturns404() {

        authenticate(Role.DEVELOPER);

        assertRejected(
                HttpStatus.NOT_FOUND,
                -1L,
                DEFECT_ID,
                0,
                10,
                USER_ID);

        verifyNoInteractions(projectRepository);
    }

    // ==========================================
    // 11. MISSING PROJECT
    // ==========================================

    @Test
    void missingProjectReturns404() {

        authenticate(Role.DEVELOPER);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(Optional.empty());

        assertRejected(
                HttpStatus.NOT_FOUND,
                PROJECT_ID,
                DEFECT_ID,
                0,
                10,
                USER_ID);
    }

    // ==========================================
    // 12. NON-MEMBER PROJECT ACCESS
    // ==========================================

    @Test
    void nonMemberCannotReadActivityHistory() {

        authenticate(Role.DEVELOPER);

        Project project = project(
                PROJECT_ID,
                ProjectStatus.ACTIVE);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(Optional.of(project));

        assertRejected(
                HttpStatus.NOT_FOUND,
                PROJECT_ID,
                DEFECT_ID,
                0,
                10,
                USER_ID);

        verifyNoInteractions(defectRepository);
    }

    // ==========================================
    // 13. NEGATIVE PAGE
    // ==========================================

    @Test
    void negativePageReturns400() {

        allowProjectAccess(
                Role.DEVELOPER,
                ProjectStatus.ACTIVE);

        assertRejected(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                DEFECT_ID,
                -1,
                10,
                USER_ID);
    }

    // ==========================================
    // 14. ZERO PAGE SIZE
    // ==========================================

    @Test
    void zeroPageSizeReturns400() {

        allowProjectAccess(
                Role.DEVELOPER,
                ProjectStatus.ACTIVE);

        assertRejected(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                DEFECT_ID,
                0,
                0,
                USER_ID);
    }

    // ==========================================
    // 15. EXCESSIVE PAGE SIZE
    // ==========================================

    @Test
    void excessivePageSizeReturns400() {

        allowProjectAccess(
                Role.DEVELOPER,
                ProjectStatus.ACTIVE);

        assertRejected(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                DEFECT_ID,
                0,
                101,
                USER_ID);
    }

    // ==========================================
    // 16. INVALID DEFECT ID
    // ==========================================

    @Test
    void invalidDefectIdReturns404() {

        allowProjectAccess(
                Role.DEVELOPER,
                ProjectStatus.ACTIVE);

        assertRejected(
                HttpStatus.NOT_FOUND,
                PROJECT_ID,
                -1L,
                0,
                10,
                USER_ID);

        verifyNoInteractions(defectRepository);
    }

    // ==========================================
    // 17. MISSING DEFECT
    // ==========================================

    @Test
    void missingDefectReturns404() {

        allowProjectAccess(
                Role.DEVELOPER,
                ProjectStatus.ACTIVE);

        when(defectRepository.findById(DEFECT_ID))
                .thenReturn(Optional.empty());

        assertRejected(
                HttpStatus.NOT_FOUND,
                PROJECT_ID,
                DEFECT_ID,
                0,
                10,
                USER_ID);
    }

    // ==========================================
    // 18. WRONG PROJECT DEFECT
    // ==========================================

    @Test
    void defectFromAnotherProjectReturns404() {

        allowProjectAccess(
                Role.DEVELOPER,
                ProjectStatus.ACTIVE);

        Defect otherProjectDefect = defect(
                project(
                        999L,
                        ProjectStatus.ACTIVE));

        when(defectRepository.findById(DEFECT_ID))
                .thenReturn(
                        Optional.of(otherProjectDefect));

        assertRejected(
                HttpStatus.NOT_FOUND,
                PROJECT_ID,
                DEFECT_ID,
                0,
                10,
                USER_ID);
    }
}
