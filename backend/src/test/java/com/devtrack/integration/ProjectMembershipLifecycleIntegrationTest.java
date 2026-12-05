
package com.devtrack.integration;

import com.devtrack.dto.project.AddProjectMemberRequest;
import com.devtrack.dto.project.ProjectCreateRequest;
import com.devtrack.dto.project.ProjectMemberResponse;
import com.devtrack.dto.project.ProjectResponse;
import com.devtrack.entity.AppUser;
import com.devtrack.entity.ProjectMember;
import com.devtrack.enums.ProjectMemberRole;
import com.devtrack.enums.Role;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.UserRepository;
import com.devtrack.service.ProjectMemberService;
import com.devtrack.service.ProjectService;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class ProjectMembershipLifecycleIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProjectMemberRepository memberRepository;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectMemberService memberService;

    @Autowired
    private EntityManager entityManager;

    // ==========================================
    // TEST DATA HELPERS
    // ==========================================

    private AppUser createUser(Role role) {

        String uniqueId = UUID.randomUUID().toString();

        AppUser user = new AppUser();

        user.setFullName("Integration " + role.name());
        user.setEmail(
                "integration-" + uniqueId + "@example.com");

        // Authentication is not exercised here.
        // This is only test entity data.
        user.setPasswordHash("unused-test-password-hash");
        user.setRole(role);
        user.setEnabled(true);

        return userRepository.save(user);
    }

    private ProjectResponse createProject(Long managerId) {

        String uniqueKey = "LIFE" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 12)
                .toUpperCase(Locale.ROOT);

        ProjectCreateRequest request = new ProjectCreateRequest(
                uniqueKey,
                "Lifecycle Integration Project",
                "Automated membership lifecycle test",
                null,
                null);

        return projectService.createProject(
                request,
                managerId);
    }

    private AddProjectMemberRequest developerRequest(
            Long developerId) {

        return new AddProjectMemberRequest(
                developerId,
                ProjectMemberRole.DEVELOPER);
    }

    private void flushAndClear() {

        entityManager.flush();
        entityManager.clear();
    }

    // ==========================================
    // COMPLETE MEMBERSHIP LIFECYCLE
    // ==========================================

    @Test
    void membershipCanBeCreatedDeactivatedAndReactivated() {

        // 1. Create users and a project.

        AppUser manager = createUser(
                Role.PROJECT_MANAGER);

        AppUser developer = createUser(
                Role.DEVELOPER);

        ProjectResponse project = createProject(manager.getId());

        Long projectId = project.id();
        Long developerId = developer.getId();

        // Creator automatically becomes a member.

        assertEquals(
                1L,
                memberRepository.countByProject_IdAndActiveTrue(
                        projectId));

        // 2. Assign developer.

        ProjectMemberResponse assigned = memberService.addMember(
                projectId,
                developerRequest(developerId),
                manager.getId());

        Long membershipId = assigned.membershipId();

        assertNotNull(membershipId);
        assertTrue(assigned.active());

        assertEquals(
                ProjectMemberRole.DEVELOPER,
                assigned.memberRole());

        flushAndClear();

        assertEquals(
                2L,
                memberRepository.countByProject_IdAndActiveTrue(
                        projectId));

        // 3. Verify developer has project access.

        ProjectResponse accessibleProject = projectService.getProjectById(
                projectId,
                developerId);

        assertEquals(
                projectId,
                accessibleProject.id());

        // 4. Deactivate developer.

        memberService.deactivateMember(
                projectId,
                membershipId,
                manager.getId());

        flushAndClear();

        ProjectMember inactive = memberRepository
                .findByProject_IdAndUser_Id(
                        projectId,
                        developerId)
                .orElseThrow();

        assertFalse(inactive.isActive());

        assertEquals(
                membershipId,
                inactive.getId());

        assertEquals(
                1L,
                memberRepository.countByProject_IdAndActiveTrue(
                        projectId));

        // Developer should no longer appear
        // in their accessible project list.

        assertTrue(
                projectService
                        .getMyProjects(developerId)
                        .stream()
                        .noneMatch(p -> p.id().equals(projectId)));

        // 5. Reactivate the same developer.

        ProjectMemberResponse reactivated = memberService.addMember(
                projectId,
                developerRequest(developerId),
                manager.getId());

        flushAndClear();

        assertEquals(
                membershipId,
                reactivated.membershipId());

        assertTrue(reactivated.active());

        // 6. Verify no duplicate membership exists.

        ProjectMember restored = memberRepository
                .findByProject_IdAndUser_Id(
                        projectId,
                        developerId)
                .orElseThrow();

        assertEquals(
                membershipId,
                restored.getId());

        assertTrue(restored.isActive());

        assertEquals(
                2L,
                memberRepository.countByProject_IdAndActiveTrue(
                        projectId));

        // 7. Verify access has been restored.

        ProjectResponse restoredProject = projectService.getProjectById(
                projectId,
                developerId);

        assertEquals(
                projectId,
                restoredProject.id());

        assertEquals(
                2,
                memberService.getProjectMembers(
                        projectId,
                        developerId).size());
    }

    // ==========================================
    // ACCESS REVOCATION
    // ==========================================

    @Test
    void deactivatedDeveloperCannotViewProject() {

        AppUser manager = createUser(
                Role.PROJECT_MANAGER);

        AppUser developer = createUser(
                Role.DEVELOPER);

        ProjectResponse project = createProject(manager.getId());

        ProjectMemberResponse membership = memberService.addMember(
                project.id(),
                developerRequest(developer.getId()),
                manager.getId());

        memberService.deactivateMember(
                project.id(),
                membership.membershipId(),
                manager.getId());

        flushAndClear();

        // Verify the project access check rejects
        // a developer with inactive membership.

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> projectService.getProjectById(
                        project.id(),
                        developer.getId()));

        assertEquals(
                HttpStatus.NOT_FOUND,
                exception.getStatusCode());
    }
}
