
package com.devtrack.service;

import com.devtrack.dto.defect.DefectCreateRequest;
import com.devtrack.dto.defect.DefectResponse;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Defect;
import com.devtrack.entity.Project;

import com.devtrack.enums.DefectPriority;
import com.devtrack.enums.DefectSeverity;
import com.devtrack.enums.DefectStatus;
import com.devtrack.enums.ProjectStatus;
import com.devtrack.enums.Role;

import com.devtrack.repository.DefectRepository;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DefectServiceTest {

    @Mock
    private DefectRepository defectRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private ProjectMemberRepository projectMemberRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private DefectService defectService;

    private static final Long PROJECT_ID = 1L;
    private static final Long USER_ID = 10L;
    private static final Long DEFECT_ID = 100L;

    // ==========================================
    // TEST DATA HELPERS
    // ==========================================

    private AppUser mockActiveUser(Role role) {

        AppUser user = new AppUser();

        ReflectionTestUtils.setField(
                user,
                "id",
                USER_ID);

        user.setFullName("Test User");
        user.setEmail("test@example.com");
        user.setRole(role);
        user.setEnabled(true);

        when(userRepository.findById(USER_ID))
                .thenReturn(Optional.of(user));

        return user;
    }

    private Project mockProject(ProjectStatus status) {

        Project project = new Project();

        ReflectionTestUtils.setField(
                project,
                "id",
                PROJECT_ID);

        project.setProjectKey("DVT");
        project.setName("DevTrack Platform");
        project.setStatus(status);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(Optional.of(project));

        return project;
    }

    private void allowMembership() {

        when(
                projectMemberRepository
                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                PROJECT_ID,
                                USER_ID))
                .thenReturn(true);
    }

    private void setupAuthorizedMember() {

        mockActiveUser(Role.DEVELOPER);
        mockProject(ProjectStatus.ACTIVE);
        allowMembership();
    }

    private DefectCreateRequest minimumRequest(
            String title,
            String description) {

        return new DefectCreateRequest(
                title,
                description,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
    }

    private DefectCreateRequest validRequest() {

        return new DefectCreateRequest(
                "Login button not responding",
                "Login form cannot be submitted",
                "Open login page and click Login",
                "Dashboard should open",
                "Nothing happens",
                "macOS Safari",
                DefectPriority.HIGH,
                DefectSeverity.MAJOR,
                LocalDate.now(ZoneOffset.UTC).plusDays(7));
    }

    private void mockSuccessfulPersistence() {

        when(
                defectRepository.saveAndFlush(
                        any(Defect.class)))
                .thenAnswer(invocation -> {

                    Defect defect = invocation.getArgument(0);

                    ReflectionTestUtils.setField(
                            defect,
                            "id",
                            DEFECT_ID);

                    ReflectionTestUtils.setField(
                            defect,
                            "version",
                            0L);

                    return defect;
                });
    }

    private void assertStatus(
            HttpStatus expectedStatus,
            Long projectId,
            DefectCreateRequest request,
            Long authenticatedUserId) {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> defectService.createDefect(
                        projectId,
                        request,
                        authenticatedUserId));

        assertEquals(
                expectedStatus,
                exception.getStatusCode());

        verify(
                defectRepository,
                never()).saveAndFlush(any(Defect.class));
    }

    // ==========================================
    // 1. SUCCESSFUL DEFECT CREATION
    // ==========================================

    @Test
    void developerCanCreateDefectWithExplicitValues() {

        setupAuthorizedMember();
        mockSuccessfulPersistence();

        DefectResponse response = defectService.createDefect(
                PROJECT_ID,
                validRequest(),
                USER_ID);

        assertEquals(DEFECT_ID, response.id());
        assertEquals(PROJECT_ID, response.projectId());
        assertEquals("DVT", response.projectKey());

        assertEquals(
                "Login button not responding",
                response.title());

        assertEquals(
                DefectStatus.NEW,
                response.status());

        assertEquals(
                DefectPriority.HIGH,
                response.priority());

        assertEquals(
                DefectSeverity.MAJOR,
                response.severity());

        assertEquals(USER_ID, response.reportedById());
        assertEquals("Test User", response.reportedByName());

        assertNull(response.assignedToId());
        assertNull(response.assignedToName());

        assertEquals(0L, response.version());

        verify(defectRepository, times(1))
                .saveAndFlush(any(Defect.class));
    }

    // ==========================================
    // 2. TESTER CAN REPORT DEFECTS
    // ==========================================

    @Test
    void testerCanCreateDefect() {

        mockActiveUser(Role.TESTER);
        mockProject(ProjectStatus.ACTIVE);
        allowMembership();
        mockSuccessfulPersistence();

        DefectResponse response = defectService.createDefect(
                PROJECT_ID,
                validRequest(),
                USER_ID);

        assertEquals(DEFECT_ID, response.id());

        verify(defectRepository)
                .saveAndFlush(any(Defect.class));
    }

    // ==========================================
    // 3. ADMIN ACCESS
    // ==========================================

    @Test
    void administratorCanCreateWithoutMembership() {

        mockActiveUser(Role.ADMIN);
        mockProject(ProjectStatus.ACTIVE);
        mockSuccessfulPersistence();

        DefectResponse response = defectService.createDefect(
                PROJECT_ID,
                validRequest(),
                USER_ID);

        assertEquals(DEFECT_ID, response.id());

        verifyNoInteractions(projectMemberRepository);

        verify(defectRepository)
                .saveAndFlush(any(Defect.class));
    }

    // ==========================================
    // 4. DEFAULT CLASSIFICATION
    // ==========================================

    @Test
    void nullPriorityAndSeverityUseDefaults() {

        setupAuthorizedMember();
        mockSuccessfulPersistence();

        DefectResponse response = defectService.createDefect(
                PROJECT_ID,
                minimumRequest(
                        "Login issue",
                        "Login does not work"),
                USER_ID);

        assertEquals(
                DefectStatus.NEW,
                response.status());

        assertEquals(
                DefectPriority.MEDIUM,
                response.priority());

        assertEquals(
                DefectSeverity.MINOR,
                response.severity());

        assertNull(response.dueDate());
        assertNull(response.assignedToId());
    }

    // ==========================================
    // 5. NORMALIZE OPTIONAL TEXT
    // ==========================================

    @Test
    void blankOptionalFieldsBecomeNull() {

        setupAuthorizedMember();
        mockSuccessfulPersistence();

        DefectCreateRequest request = new DefectCreateRequest(
                "  Login issue  ",
                "  Login fails  ",
                "   ",
                "",
                null,
                "   ",
                null,
                null,
                null);

        DefectResponse response = defectService.createDefect(
                PROJECT_ID,
                request,
                USER_ID);

        assertEquals(
                "Login issue",
                response.title());

        assertEquals(
                "Login fails",
                response.description());

        assertNull(response.reproductionSteps());
        assertNull(response.expectedResult());
        assertNull(response.actualResult());
        assertNull(response.environment());
    }

    // ==========================================
    // 6. MISSING AUTHENTICATION
    // ==========================================

    @Test
    void nullAuthenticatedUserReturns401() {

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                PROJECT_ID,
                validRequest(),
                null);

        verifyNoInteractions(
                userRepository,
                projectRepository,
                projectMemberRepository);
    }

    // ==========================================
    // 7. UNKNOWN USER
    // ==========================================

    @Test
    void unknownUserReturns401() {

        when(userRepository.findById(USER_ID))
                .thenReturn(Optional.empty());

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                PROJECT_ID,
                validRequest(),
                USER_ID);

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    // ==========================================
    // 8. DISABLED USER
    // ==========================================

    @Test
    void disabledUserReturns401() {

        AppUser user = mockActiveUser(Role.DEVELOPER);
        user.setEnabled(false);

        assertStatus(
                HttpStatus.UNAUTHORIZED,
                PROJECT_ID,
                validRequest(),
                USER_ID);

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    // ==========================================
    // 9. INVALID PROJECT ID
    // ==========================================

    @Test
    void invalidProjectIdReturns404() {

        mockActiveUser(Role.DEVELOPER);

        assertStatus(
                HttpStatus.NOT_FOUND,
                -1L,
                validRequest(),
                USER_ID);

        verifyNoInteractions(
                projectRepository,
                projectMemberRepository);
    }

    // ==========================================
    // 10. MISSING PROJECT
    // ==========================================

    @Test
    void missingProjectReturns404() {

        mockActiveUser(Role.DEVELOPER);

        when(projectRepository.findById(PROJECT_ID))
                .thenReturn(Optional.empty());

        assertStatus(
                HttpStatus.NOT_FOUND,
                PROJECT_ID,
                validRequest(),
                USER_ID);

        verifyNoInteractions(projectMemberRepository);
    }

    // ==========================================
    // 11. USER WITHOUT PROJECT MEMBERSHIP
    // ==========================================

    @Test
    void nonMemberCannotCreateDefect() {

        mockActiveUser(Role.DEVELOPER);
        mockProject(ProjectStatus.ACTIVE);

        // Membership repository returns false by default.

        assertStatus(
                HttpStatus.NOT_FOUND,
                PROJECT_ID,
                validRequest(),
                USER_ID);

        verify(projectMemberRepository)
                .existsByProject_IdAndUser_IdAndActiveTrue(
                        PROJECT_ID,
                        USER_ID);
    }

    // ==========================================
    // 12. ARCHIVED PROJECT
    // ==========================================

    @Test
    void archivedProjectReturns409() {

        mockActiveUser(Role.DEVELOPER);
        mockProject(ProjectStatus.ARCHIVED);
        allowMembership();

        assertStatus(
                HttpStatus.CONFLICT,
                PROJECT_ID,
                validRequest(),
                USER_ID);
    }

    // ==========================================
    // 13. NULL REQUEST
    // ==========================================

    @Test
    void nullRequestReturns400() {

        setupAuthorizedMember();

        assertStatus(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                null,
                USER_ID);
    }

    // ==========================================
    // 14. BLANK TITLE
    // ==========================================

    @Test
    void blankTitleReturns400() {

        setupAuthorizedMember();

        assertStatus(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                minimumRequest(
                        "   ",
                        "Valid description"),
                USER_ID);
    }

    // ==========================================
    // 15. BLANK DESCRIPTION
    // ==========================================

    @Test
    void blankDescriptionReturns400() {

        setupAuthorizedMember();

        assertStatus(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                minimumRequest(
                        "Valid title",
                        "   "),
                USER_ID);
    }

    // ==========================================
    // 16. TITLE LENGTH VALIDATION
    // ==========================================

    @Test
    void titleLongerThan200CharactersReturns400() {

        setupAuthorizedMember();

        assertStatus(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                minimumRequest(
                        "A".repeat(201),
                        "Valid description"),
                USER_ID);
    }

    // ==========================================
    // 17. DESCRIPTION LENGTH VALIDATION
    // ==========================================

    @Test
    void descriptionLongerThan5000Returns400() {

        setupAuthorizedMember();

        assertStatus(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                minimumRequest(
                        "Valid title",
                        "A".repeat(5001)),
                USER_ID);
    }

    // ==========================================
    // 18. OPTIONAL FIELD LENGTH VALIDATION
    // ==========================================

    @Test
    void oversizedReproductionStepsReturn400() {

        setupAuthorizedMember();

        DefectCreateRequest request = new DefectCreateRequest(
                "Login issue",
                "Login fails",
                "A".repeat(5001),
                null,
                null,
                null,
                null,
                null,
                null);

        assertStatus(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                request,
                USER_ID);
    }

    // ==========================================
    // 19. PAST DUE DATE
    // ==========================================

    @Test
    void pastDueDateReturns400() {

        setupAuthorizedMember();

        DefectCreateRequest request = new DefectCreateRequest(
                "Login issue",
                "Login fails",
                null,
                null,
                null,
                null,
                null,
                null,
                LocalDate.now(ZoneOffset.UTC)
                        .minusDays(1));

        assertStatus(
                HttpStatus.BAD_REQUEST,
                PROJECT_ID,
                request,
                USER_ID);
    }
}
