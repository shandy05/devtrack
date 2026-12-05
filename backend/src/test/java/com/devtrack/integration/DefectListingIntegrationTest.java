
package com.devtrack.integration;

import com.devtrack.dto.defect.DefectCreateRequest;
import com.devtrack.dto.defect.DefectResponse;
import com.devtrack.dto.project.ProjectCreateRequest;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.Defect;
import com.devtrack.entity.Project;

import com.devtrack.enums.DefectPriority;
import com.devtrack.enums.DefectSeverity;
import com.devtrack.enums.DefectStatus;
import com.devtrack.enums.ProjectStatus;
import com.devtrack.enums.Role;

import com.devtrack.repository.DefectRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;

import com.devtrack.service.DefectService;
import com.devtrack.service.ProjectService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class DefectListingIntegrationTest {

    @Autowired
    private DefectService defectService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private DefectRepository defectRepository;

    // ==========================================
    // TEST DATA HELPERS
    // ==========================================

    private AppUser createUser(Role role) {

        String uniqueId = UUID.randomUUID().toString();

        AppUser user = new AppUser();

        user.setFullName("Listing Test " + role.name());

        user.setEmail(
                "listing-" + uniqueId + "@example.com");

        user.setPasswordHash(
                "unused-test-password-hash");

        user.setRole(role);
        user.setEnabled(true);

        return userRepository.saveAndFlush(user);
    }

    private Long createProject(Long managerId) {

        String projectKey = "LIST" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 12)
                .toUpperCase(Locale.ROOT);

        ProjectCreateRequest request = new ProjectCreateRequest(
                projectKey,
                "Defect Listing Test Project",
                "Integration test project",
                null,
                null);

        return projectService
                .createProject(request, managerId)
                .id();
    }

    private DefectResponse createDefect(
            Long projectId,
            Long reporterId,
            String title,
            DefectPriority priority,
            DefectSeverity severity) {

        DefectCreateRequest request = new DefectCreateRequest(
                title,
                "Integration test defect: " + title,
                null,
                null,
                null,
                null,
                priority,
                severity,
                null);

        return defectService.createDefect(
                projectId,
                request,
                reporterId);
    }

    private Page<DefectResponse> listDefects(
            Long projectId,
            Long userId) {

        return defectService.getProjectDefects(
                projectId,
                null,
                null,
                null,
                0,
                10,
                userId);
    }

    private void updateStatus(
            Long defectId,
            DefectStatus status) {

        Defect defect = defectRepository
                .findById(defectId)
                .orElseThrow();

        defect.setStatus(status);

        defectRepository.saveAndFlush(defect);
    }

    private void assertHttpStatus(
            HttpStatus expected,
            org.junit.jupiter.api.function.Executable action) {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                action);

        assertEquals(
                expected,
                exception.getStatusCode());
    }

    // ==========================================
    // TEST 1: LIST AND MAP DEFECTS
    // ==========================================

    @Test
    void projectManagerCanListProjectDefects() {

        AppUser manager = createUser(
                Role.PROJECT_MANAGER);

        Long projectId = createProject(manager.getId());

        DefectResponse created = createDefect(
                projectId,
                manager.getId(),
                "Login button failure",
                DefectPriority.HIGH,
                DefectSeverity.MAJOR);

        Page<DefectResponse> result = listDefects(projectId, manager.getId());

        assertEquals(1, result.getTotalElements());
        assertEquals(1, result.getTotalPages());
        assertEquals(0, result.getNumber());

        DefectResponse defect = result.getContent().get(0);

        assertEquals(created.id(), defect.id());
        assertEquals(projectId, defect.projectId());

        assertEquals(
                "Login button failure",
                defect.title());

        assertEquals(
                DefectStatus.NEW,
                defect.status());

        assertEquals(
                DefectPriority.HIGH,
                defect.priority());

        assertEquals(
                DefectSeverity.MAJOR,
                defect.severity());

        assertEquals(
                manager.getId(),
                defect.reportedById());

        assertNull(defect.assignedToId());
        assertNotNull(defect.createdAt());
    }

    // ==========================================
    // TEST 2: COMBINED FILTERS
    // ==========================================

    @Test
    void combinedFiltersReturnOnlyMatchingDefects() {

        AppUser manager = createUser(
                Role.PROJECT_MANAGER);

        Long projectId = createProject(manager.getId());

        DefectResponse matching = createDefect(
                projectId,
                manager.getId(),
                "Matching defect",
                DefectPriority.HIGH,
                DefectSeverity.MAJOR);

        createDefect(
                projectId,
                manager.getId(),
                "Wrong severity",
                DefectPriority.HIGH,
                DefectSeverity.MINOR);

        createDefect(
                projectId,
                manager.getId(),
                "Wrong priority",
                DefectPriority.LOW,
                DefectSeverity.MAJOR);

        DefectResponse differentStatus = createDefect(
                projectId,
                manager.getId(),
                "Wrong status",
                DefectPriority.HIGH,
                DefectSeverity.MAJOR);

        updateStatus(
                differentStatus.id(),
                DefectStatus.IN_PROGRESS);

        Page<DefectResponse> result = defectService.getProjectDefects(
                projectId,
                DefectStatus.NEW,
                DefectPriority.HIGH,
                DefectSeverity.MAJOR,
                0,
                10,
                manager.getId());

        assertEquals(1, result.getTotalElements());

        assertEquals(
                matching.id(),
                result.getContent().get(0).id());
    }

    // ==========================================
    // TEST 3: INDIVIDUAL FILTERS
    // ==========================================

    @Test
    void individualStatusPriorityAndSeverityFiltersWork() {

        AppUser manager = createUser(
                Role.PROJECT_MANAGER);

        Long projectId = createProject(manager.getId());

        DefectResponse first = createDefect(
                projectId,
                manager.getId(),
                "High priority defect",
                DefectPriority.HIGH,
                DefectSeverity.MAJOR);

        DefectResponse second = createDefect(
                projectId,
                manager.getId(),
                "Low priority defect",
                DefectPriority.LOW,
                DefectSeverity.MINOR);

        updateStatus(
                second.id(),
                DefectStatus.ASSIGNED);

        Page<DefectResponse> byStatus = defectService.getProjectDefects(
                projectId,
                DefectStatus.ASSIGNED,
                null,
                null,
                0,
                10,
                manager.getId());

        assertEquals(1, byStatus.getTotalElements());

        assertEquals(
                second.id(),
                byStatus.getContent().get(0).id());

        Page<DefectResponse> byPriority = defectService.getProjectDefects(
                projectId,
                null,
                DefectPriority.HIGH,
                null,
                0,
                10,
                manager.getId());

        assertEquals(1, byPriority.getTotalElements());

        assertEquals(
                first.id(),
                byPriority.getContent().get(0).id());

        Page<DefectResponse> bySeverity = defectService.getProjectDefects(
                projectId,
                null,
                null,
                DefectSeverity.MINOR,
                0,
                10,
                manager.getId());

        assertEquals(1, bySeverity.getTotalElements());

        assertEquals(
                second.id(),
                bySeverity.getContent().get(0).id());
    }

    // ==========================================
    // TEST 4: PROJECT ISOLATION
    // ==========================================

    @Test
    void defectsFromOtherProjectsAreExcluded() {

        AppUser manager = createUser(
                Role.PROJECT_MANAGER);

        Long firstProjectId = createProject(manager.getId());

        Long secondProjectId = createProject(manager.getId());

        DefectResponse firstDefect = createDefect(
                firstProjectId,
                manager.getId(),
                "First project defect",
                DefectPriority.HIGH,
                DefectSeverity.MAJOR);

        createDefect(
                secondProjectId,
                manager.getId(),
                "Second project defect",
                DefectPriority.HIGH,
                DefectSeverity.MAJOR);

        Page<DefectResponse> result = listDefects(
                firstProjectId,
                manager.getId());

        assertEquals(1, result.getTotalElements());

        assertEquals(
                firstDefect.id(),
                result.getContent().get(0).id());
    }

    // ==========================================
    // TEST 5: PAGINATION AND SORTING
    // ==========================================

    @Test
    void paginationReturnsNewestDefectsFirst() {

        AppUser manager = createUser(
                Role.PROJECT_MANAGER);

        Long projectId = createProject(manager.getId());

        DefectResponse first = createDefect(
                projectId,
                manager.getId(),
                "First defect",
                DefectPriority.LOW,
                DefectSeverity.MINOR);

        DefectResponse second = createDefect(
                projectId,
                manager.getId(),
                "Second defect",
                DefectPriority.MEDIUM,
                DefectSeverity.MAJOR);

        DefectResponse third = createDefect(
                projectId,
                manager.getId(),
                "Third defect",
                DefectPriority.HIGH,
                DefectSeverity.CRITICAL);

        Page<DefectResponse> pageZero = defectService.getProjectDefects(
                projectId,
                null,
                null,
                null,
                0,
                1,
                manager.getId());

        Page<DefectResponse> pageOne = defectService.getProjectDefects(
                projectId,
                null,
                null,
                null,
                1,
                1,
                manager.getId());

        Page<DefectResponse> pageTwo = defectService.getProjectDefects(
                projectId,
                null,
                null,
                null,
                2,
                1,
                manager.getId());

        assertEquals(3, pageZero.getTotalElements());
        assertEquals(3, pageZero.getTotalPages());

        assertEquals(
                third.id(),
                pageZero.getContent().get(0).id());

        assertEquals(
                second.id(),
                pageOne.getContent().get(0).id());

        assertEquals(
                first.id(),
                pageTwo.getContent().get(0).id());
    }

    // ==========================================
    // TEST 6: EMPTY FILTER RESULTS
    // ==========================================

    @Test
    void unmatchedFilterReturnsEmptyPage() {

        AppUser manager = createUser(
                Role.PROJECT_MANAGER);

        Long projectId = createProject(manager.getId());

        createDefect(
                projectId,
                manager.getId(),
                "New defect",
                DefectPriority.HIGH,
                DefectSeverity.MAJOR);

        Page<DefectResponse> result = defectService.getProjectDefects(
                projectId,
                DefectStatus.REJECTED,
                null,
                null,
                0,
                10,
                manager.getId());

        assertTrue(result.isEmpty());
        assertEquals(0, result.getTotalElements());
    }

    // ==========================================
    // TEST 7: NON-MEMBER ACCESS
    // ==========================================

    @Test
    void nonMemberCannotListProjectDefects() {

        AppUser manager = createUser(
                Role.PROJECT_MANAGER);

        AppUser outsider = createUser(
                Role.DEVELOPER);

        Long projectId = createProject(manager.getId());

        createDefect(
                projectId,
                manager.getId(),
                "Private defect",
                DefectPriority.HIGH,
                DefectSeverity.MAJOR);

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                () -> listDefects(
                        projectId,
                        outsider.getId()));
    }

    // ==========================================
    // TEST 8: ARCHIVED PROJECT READ ACCESS
    // ==========================================

    @Test
    void activeMemberCanReadArchivedProjectDefects() {

        AppUser manager = createUser(
                Role.PROJECT_MANAGER);

        Long projectId = createProject(manager.getId());

        createDefect(
                projectId,
                manager.getId(),
                "Historical defect",
                DefectPriority.HIGH,
                DefectSeverity.MAJOR);

        Project project = projectRepository
                .findById(projectId)
                .orElseThrow();

        project.setStatus(ProjectStatus.ARCHIVED);

        projectRepository.saveAndFlush(project);

        Page<DefectResponse> result = listDefects(
                projectId,
                manager.getId());

        assertEquals(1, result.getTotalElements());
    }

    // ==========================================
    // TEST 9: INVALID PAGINATION
    // ==========================================

    @Test
    void invalidPaginationReturns400() {

        AppUser manager = createUser(
                Role.PROJECT_MANAGER);

        Long projectId = createProject(manager.getId());

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> defectService.getProjectDefects(
                        projectId,
                        null,
                        null,
                        null,
                        -1,
                        10,
                        manager.getId()));

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> defectService.getProjectDefects(
                        projectId,
                        null,
                        null,
                        null,
                        0,
                        0,
                        manager.getId()));

        assertHttpStatus(
                HttpStatus.BAD_REQUEST,
                () -> defectService.getProjectDefects(
                        projectId,
                        null,
                        null,
                        null,
                        0,
                        101,
                        manager.getId()));
    }

    // ==========================================
    // TEST 10: DISABLED USER
    // ==========================================

    @Test
    void disabledUserCannotListDefects() {

        AppUser manager = createUser(
                Role.PROJECT_MANAGER);

        Long projectId = createProject(manager.getId());

        manager.setEnabled(false);
        userRepository.saveAndFlush(manager);

        assertHttpStatus(
                HttpStatus.UNAUTHORIZED,
                () -> listDefects(
                        projectId,
                        manager.getId()));
    }

    // ==========================================
    // TEST 11: UNKNOWN PROJECT
    // ==========================================

    @Test
    void missingProjectReturns404() {

        AppUser manager = createUser(
                Role.PROJECT_MANAGER);

        assertHttpStatus(
                HttpStatus.NOT_FOUND,
                () -> listDefects(
                        -1L,
                        manager.getId()));
    }
}
