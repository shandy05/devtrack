
package com.devtrack.service;

import com.devtrack.dto.project.AddProjectMemberRequest;
import com.devtrack.dto.project.ProjectMemberResponse;
import com.devtrack.entity.AppUser;
import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectMember;
import com.devtrack.enums.ProjectMemberRole;
import com.devtrack.enums.ProjectStatus;
import com.devtrack.enums.Role;
import com.devtrack.repository.ProjectMemberRepository;
import com.devtrack.repository.ProjectRepository;
import com.devtrack.repository.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

@Service
public class ProjectMemberService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;

    public ProjectMemberService(
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
    }

    // ==========================================
    // ADD OR REACTIVATE PROJECT MEMBER
    // ==========================================

    @Transactional
    public ProjectMemberResponse addMember(
            Long projectId,
            AddProjectMemberRequest request,
            Long authenticatedUserId) {

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        Project project = requireProject(projectId);

        boolean isAdmin = actor.getRole() == Role.ADMIN;

        boolean isAuthorizedProjectManager = false;

        if (actor.getRole() == Role.PROJECT_MANAGER) {
            isAuthorizedProjectManager = projectMemberRepository
                    .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                            projectId,
                            actor.getId(),
                            ProjectMemberRole.PROJECT_MANAGER);
        }

        if (!isAdmin && !isAuthorizedProjectManager) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You cannot manage this project's members");
        }

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot add members to an archived project");
        }

        if (request == null
                || request.userId() == null
                || request.userId() <= 0
                || request.memberRole() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Valid user ID and member role are required");
        }

        if (request.memberRole() == ProjectMemberRole.PROJECT_MANAGER
                && !isAdmin) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only administrators can assign project managers");
        }

        AppUser targetUser = userRepository
                .findById(request.userId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "User not found"));

        if (!targetUser.isEnabled()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Cannot assign a disabled user");
        }

        Role requiredPlatformRole = switch (request.memberRole()) {
            case DEVELOPER -> Role.DEVELOPER;
            case TESTER -> Role.TESTER;
            case PROJECT_MANAGER -> Role.PROJECT_MANAGER;
        };

        if (targetUser.getRole() != requiredPlatformRole) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Project member role does not match "
                            + "the user's platform role");
        }

        Optional<ProjectMember> existingMembership = projectMemberRepository
                .findByProject_IdAndUser_Id(
                        projectId,
                        targetUser.getId());

        ProjectMember membership;

        if (existingMembership.isPresent()) {

            membership = existingMembership.get();

            if (membership.isActive()) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "User is already an active project member");
            }

            membership.setActive(true);
            membership.setMemberRole(
                    request.memberRole());

        } else {

            membership = new ProjectMember();

            membership.setProject(project);
            membership.setUser(targetUser);
            membership.setMemberRole(
                    request.memberRole());
            membership.setActive(true);
        }

        ProjectMember savedMembership = projectMemberRepository.save(membership);

        return toMemberResponse(
                savedMembership,
                project);
    }

    // ==========================================
    // LIST ACTIVE PROJECT MEMBERS
    // ==========================================

    @Transactional(readOnly = true)
    public List<ProjectMemberResponse> getProjectMembers(
            Long projectId,
            Long authenticatedUserId) {

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        Project project = requireProject(projectId);

        boolean isAdmin = actor.getRole() == Role.ADMIN;

        boolean isCreator = project.getCreatedBy()
                .getId()
                .equals(actor.getId());

        boolean isActiveMember = false;

        if (!isAdmin && !isCreator) {
            isActiveMember = projectMemberRepository
                    .existsByProject_IdAndUser_IdAndActiveTrue(
                            projectId,
                            actor.getId());
        }

        if (!isAdmin && !isCreator && !isActiveMember) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Project not found");
        }

        List<ProjectMember> members = projectMemberRepository
                .findByProject_IdAndActiveTrue(
                        projectId);

        return members.stream()
                .map(member -> toMemberResponse(member, project))
                .toList();
    }

    // ==========================================
    // DEACTIVATE PROJECT MEMBER
    // ==========================================

    @Transactional
    public void deactivateMember(
            Long projectId,
            Long membershipId,
            Long authenticatedUserId) {

        // 1. Authenticate the current user.

        AppUser actor = requireActiveUser(
                authenticatedUserId);

        // 2. Verify the project.

        Project project = requireProject(projectId);

        // 3. Check project-management permissions.

        boolean isAdmin = actor.getRole() == Role.ADMIN;

        boolean isAuthorizedProjectManager = false;

        if (actor.getRole() == Role.PROJECT_MANAGER) {
            isAuthorizedProjectManager = projectMemberRepository
                    .existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
                            projectId,
                            actor.getId(),
                            ProjectMemberRole.PROJECT_MANAGER);
        }

        if (!isAdmin && !isAuthorizedProjectManager) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You cannot manage this project's members");
        }

        // 4. Reject changes to archived projects.

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot modify members of an archived project");
        }

        // 5. Validate membership ID.

        if (membershipId == null || membershipId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Project membership not found");
        }

        // 6. Find membership.

        ProjectMember membership = projectMemberRepository
                .findById(membershipId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Project membership not found"));

        // 7. Confirm membership belongs to this project.

        if (!membership.getProject()
                .getId()
                .equals(projectId)) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Project membership not found");
        }

        // 8. Check whether membership is already inactive.

        if (!membership.isActive()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Project membership is already inactive");
        }

        // 9. Protect the project's creator.

        Long creatorId = project.getCreatedBy().getId();
        Long targetUserId = membership.getUser().getId();

        if (creatorId.equals(targetUserId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The project creator cannot be removed");
        }

        // 10. Prevent users from deactivating
        // their own memberships.

        if (actor.getId().equals(targetUserId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "You cannot deactivate your own membership");
        }

        // 11. Only admins can remove project managers.

        if (membership.getMemberRole() == ProjectMemberRole.PROJECT_MANAGER
                && !isAdmin) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only administrators can remove project managers");
        }

        // 12. Soft-delete membership.
        // Preserve the database record.

        membership.setActive(false);

        projectMemberRepository.save(membership);
    }

    // ==========================================
    // SHARED HELPERS
    // ==========================================

    private AppUser requireActiveUser(
            Long authenticatedUserId) {

        if (authenticatedUserId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required");
        }

        return userRepository
                .findById(authenticatedUserId)
                .filter(AppUser::isEnabled)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Invalid or inactive account"));
    }

    private Project requireProject(Long projectId) {

        if (projectId == null || projectId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Project not found");
        }

        return projectRepository
                .findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Project not found"));
    }

    private ProjectMemberResponse toMemberResponse(
            ProjectMember membership,
            Project project) {

        AppUser user = membership.getUser();

        return new ProjectMemberResponse(
                membership.getId(),
                project.getId(),
                project.getProjectKey(),
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                membership.getMemberRole(),
                membership.isActive(),
                membership.getJoinedAt());
    }
}
