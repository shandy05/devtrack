
package com.devtrack.service;

import com.devtrack.dto.project.ProjectCreateRequest;
import com.devtrack.dto.project.ProjectResponse;
import com.devtrack.dto.project.ProjectUpdateRequest;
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
import java.util.Locale;

@Service
public class ProjectService {

        private final ProjectRepository projectRepository;
        private final ProjectMemberRepository projectMemberRepository;
        private final UserRepository userRepository;

        public ProjectService(
                        ProjectRepository projectRepository,
                        ProjectMemberRepository projectMemberRepository,
                        UserRepository userRepository) {
                this.projectRepository = projectRepository;
                this.projectMemberRepository = projectMemberRepository;
                this.userRepository = userRepository;
        }

        // ==========================================
        // CREATE PROJECT
        // ==========================================

        @Transactional
        public ProjectResponse createProject(
                        ProjectCreateRequest request,
                        Long authenticatedUserId) {

                AppUser creator = requireActiveUser(
                                authenticatedUserId);

                if (creator.getRole() != Role.ADMIN
                                && creator.getRole() != Role.PROJECT_MANAGER) {

                        throw new ResponseStatusException(
                                        HttpStatus.FORBIDDEN,
                                        "Only administrators and project managers "
                                                        + "can create projects");
                }

                if (request == null) {
                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Project information is required");
                }

                String projectKey = request.projectKey() == null
                                ? ""
                                : request.projectKey()
                                                .toUpperCase(Locale.ROOT);

                if (!projectKey.matches(
                                "^[A-Z][A-Z0-9]{1,19}$")) {
                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Invalid project key");
                }

                String projectName = request.name() == null
                                ? ""
                                : request.name().trim();

                if (projectName.length() < 3
                                || projectName.length() > 150) {

                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Project name must contain "
                                                        + "3 to 150 characters");
                }

                String description = request.description() == null
                                ? null
                                : request.description().trim();

                if (description != null
                                && description.length() > 2000) {

                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Description must not exceed 2000 characters");
                }

                if (request.startDate() != null
                                && request.targetEndDate() != null
                                && request.targetEndDate()
                                                .isBefore(request.startDate())) {

                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Target end date cannot be earlier "
                                                        + "than start date");
                }

                if (projectRepository.existsByProjectKeyIgnoreCase(
                                projectKey)) {
                        throw new ResponseStatusException(
                                        HttpStatus.CONFLICT,
                                        "Project key already exists");
                }

                Project project = new Project();

                project.setProjectKey(projectKey);
                project.setName(projectName);
                project.setDescription(description);
                project.setStatus(ProjectStatus.PLANNING);
                project.setCreatedBy(creator);
                project.setStartDate(request.startDate());
                project.setTargetEndDate(request.targetEndDate());

                Project savedProject = projectRepository.save(
                                project);

                ProjectMember membership = new ProjectMember();

                membership.setProject(savedProject);
                membership.setUser(creator);
                membership.setMemberRole(
                                ProjectMemberRole.PROJECT_MANAGER);
                membership.setActive(true);

                projectMemberRepository.save(membership);

                return toProjectResponse(savedProject);
        }

        // ==========================================
        // LIST ACCESSIBLE PROJECTS
        // ==========================================

        @Transactional(readOnly = true)
        public List<ProjectResponse> getMyProjects(
                        Long authenticatedUserId) {

                AppUser user = requireActiveUser(
                                authenticatedUserId);

                List<Project> projects;

                if (user.getRole() == Role.ADMIN) {

                        projects = projectRepository
                                        .findAllByOrderByCreatedAtDesc();

                } else {

                        projects = projectRepository
                                        .findAccessibleProjects(user.getId());
                }

                return projects.stream()
                                .map(this::toProjectResponse)
                                .toList();
        }

        // ==========================================
        // GET PROJECT BY ID
        // ==========================================

        @Transactional(readOnly = true)
        public ProjectResponse getProjectById(
                        Long projectId,
                        Long authenticatedUserId) {

                AppUser user = requireActiveUser(
                                authenticatedUserId);

                if (projectId == null || projectId <= 0) {
                        throw new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "Project not found");
                }

                Project project = projectRepository
                                .findById(projectId)
                                .orElseThrow(() -> new ResponseStatusException(
                                                HttpStatus.NOT_FOUND,
                                                "Project not found"));

                boolean isAdmin = user.getRole() == Role.ADMIN;

                boolean isCreator = project.getCreatedBy()
                                .getId()
                                .equals(user.getId());

                boolean isActiveMember = false;

                if (!isAdmin && !isCreator) {
                        isActiveMember = projectMemberRepository
                                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                                        projectId,
                                                        user.getId());
                }

                if (!isAdmin && !isCreator && !isActiveMember) {

                        throw new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "Project not found");
                }

                return toProjectResponse(project);
        }

        // ==========================================
        // UPDATE PROJECT METADATA — NEW
        // ==========================================

        @Transactional
        public ProjectResponse updateProject(
                        Long projectId,
                        ProjectUpdateRequest request,
                        Long authenticatedUserId) {

                // 1. Authentication and account status.

                AppUser user = requireActiveUser(
                                authenticatedUserId);

                // 2. Validate project identifier.

                if (projectId == null || projectId <= 0) {
                        throw new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "Project not found");
                }

                // 3. Load existing project.

                Project project = projectRepository
                                .findById(projectId)
                                .orElseThrow(() -> new ResponseStatusException(
                                                HttpStatus.NOT_FOUND,
                                                "Project not found"));

                // 4. Check visibility and edit permissions.
                //
                // ADMIN:
                // May update any project.
                //
                // PROJECT_MANAGER:
                // May update projects they created.
                //
                // Other active members:
                // May read but cannot edit metadata.
                //
                // Nonmembers:
                // Receive 404 instead of project details.

                boolean isAdmin = user.getRole() == Role.ADMIN;

                boolean isCreator = project.getCreatedBy()
                                .getId()
                                .equals(user.getId());

                boolean isActiveMember = false;

                if (!isAdmin && !isCreator) {
                        isActiveMember = projectMemberRepository
                                        .existsByProject_IdAndUser_IdAndActiveTrue(
                                                        projectId,
                                                        user.getId());
                }

                if (!isAdmin && !isCreator && !isActiveMember) {
                        throw new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "Project not found");
                }

                boolean canEdit = isAdmin
                                || (isCreator
                                                && user.getRole() == Role.PROJECT_MANAGER);

                if (!canEdit) {
                        throw new ResponseStatusException(
                                        HttpStatus.FORBIDDEN,
                                        "You cannot edit this project's metadata");
                }

                // 5. Validate request presence.

                if (request == null) {
                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Project information is required");
                }

                // 6. Normalize and validate project name.

                String projectName = request.name() == null
                                ? ""
                                : request.name().trim();

                if (projectName.length() < 3
                                || projectName.length() > 150) {

                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Project name must contain "
                                                        + "3 to 150 characters");
                }

                // 7. Normalize and validate description.

                String description = request.description() == null
                                ? null
                                : request.description().trim();

                if (description != null
                                && description.length() > 2000) {

                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Description must not exceed 2000 characters");
                }

                // 8. Validate optional date range.

                if (request.startDate() != null
                                && request.targetEndDate() != null
                                && request.targetEndDate()
                                                .isBefore(request.startDate())) {

                        throw new ResponseStatusException(
                                        HttpStatus.BAD_REQUEST,
                                        "Target end date cannot be earlier "
                                                        + "than start date");
                }

                // 9. Update editable metadata only.
                //
                // Never change:
                // - Project ID
                // - Project key
                // - Project creator
                // - Project status
                // - Team memberships

                project.setName(projectName);
                project.setDescription(description);
                project.setStartDate(request.startDate());
                project.setTargetEndDate(request.targetEndDate());

                // 10. Persist within the current transaction.

                Project savedProject = projectRepository.save(
                                project);

                return toProjectResponse(savedProject);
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

        private ProjectResponse toProjectResponse(
                        Project project) {

                AppUser creator = project.getCreatedBy();

                return new ProjectResponse(
                                project.getId(),
                                project.getProjectKey(),
                                project.getName(),
                                project.getDescription(),
                                project.getStatus(),
                                creator.getId(),
                                creator.getFullName(),
                                project.getStartDate(),
                                project.getTargetEndDate(),
                                project.getCreatedAt(),
                                project.getUpdatedAt());
        }
}
