
package com.devtrack.controller;

import com.devtrack.dto.admin.AdminUserResponse;
import com.devtrack.dto.admin.AdminAuditLogResponse;
import com.devtrack.dto.admin.AdminAuditLogPageResponse;

import com.devtrack.entity.AppUser;
import com.devtrack.entity.AdminAuditLog;
import com.devtrack.entity.AdminAuditLog.ActionType;

import com.devtrack.enums.Role;

import com.devtrack.repository.UserRepository;
import com.devtrack.repository.AdminAuditLogRepository;

import jakarta.persistence.EntityManager;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import org.springframework.http.HttpStatus;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import org.springframework.transaction.annotation.Transactional;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminUserController {

    private final UserRepository userRepository;
    private final AdminAuditLogRepository auditRepository;
    private final EntityManager entityManager;

    public AdminUserController(
            UserRepository userRepository,
            AdminAuditLogRepository auditRepository,
            EntityManager entityManager) {
        this.userRepository = userRepository;
        this.auditRepository = auditRepository;
        this.entityManager = entityManager;
    }

    // ==========================================
    // REQUEST DTOs
    // ==========================================

    public record UpdateRoleRequest(
            Role role) {
    }

    public record UpdateStatusRequest(
            Boolean enabled) {
    }

    // ==========================================
    // LIST REGISTERED USERS
    // GET /api/admin/users
    // ==========================================

    @GetMapping("/users")
    @Transactional(readOnly = true)
    public List<AdminUserResponse> getUsers(
            @AuthenticationPrincipal Jwt jwt) {
        requireAdmin(jwt);

        return userRepository.findAll()
                .stream()
                .sorted(
                        Comparator.comparing(
                                AppUser::getId))
                .map(this::toUserResponse)
                .toList();
    }

    // ==========================================
    // CHANGE USER ROLE
    // PATCH /api/admin/users/{userId}/role
    // ==========================================

    @PatchMapping("/users/{userId}/role")
    @Transactional
    public AdminUserResponse updateRole(
            @PathVariable Long userId,
            @RequestBody UpdateRoleRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        AppUser admin = requireAdmin(jwt);

        AppUser target = requireTarget(userId);

        preventProtectedAccountChange(
                admin,
                target);

        if (request == null ||
                request.role() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A valid role is required");
        }

        Role newRole = request.role();

        // ADMIN role assignment is deliberately
        // excluded from ordinary user management.

        if (newRole == Role.ADMIN) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Admin role assignment is protected");
        }

        Role previousRole = target.getRole();

        // No actual change, so no audit entry.

        if (previousRole == newRole) {
            return toUserResponse(target);
        }

        // A platform role must remain consistent
        // with the user's project memberships.

        if (hasActiveProjectMembership(userId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Remove active project memberships before changing this user's role");
        }

        // ======================================
        // UPDATE USER
        // ======================================

        target.setRole(newRole);

        AppUser savedUser = userRepository.save(
                target);

        // ======================================
        // RECORD AUDIT EVENT
        // ======================================
        //
        // Both writes share this transaction.
        // If either write fails, the transaction
        // rolls back.
        // ======================================

        auditRepository.save(
                new AdminAuditLog(
                        admin.getId(),
                        admin.getEmail(),
                        savedUser.getId(),
                        savedUser.getEmail(),
                        ActionType.ROLE_CHANGED,
                        previousRole.name(),
                        newRole.name()));

        return toUserResponse(savedUser);
    }

    // ==========================================
    // ENABLE OR DISABLE USER
    // PATCH /api/admin/users/{userId}/status
    // ==========================================

    @PatchMapping("/users/{userId}/status")
    @Transactional
    public AdminUserResponse updateStatus(
            @PathVariable Long userId,
            @RequestBody UpdateStatusRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        AppUser admin = requireAdmin(jwt);

        AppUser target = requireTarget(userId);

        preventProtectedAccountChange(
                admin,
                target);

        if (request == null ||
                request.enabled() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Enabled status is required");
        }

        boolean previousEnabled = target.isEnabled();

        boolean newEnabled = request.enabled();

        // No state change: don't create
        // an unnecessary audit event.

        if (previousEnabled == newEnabled) {
            return toUserResponse(target);
        }

        // ======================================
        // UPDATE ACCOUNT
        // ======================================

        target.setEnabled(newEnabled);

        AppUser savedUser = userRepository.save(
                target);

        // ======================================
        // DETERMINE AUDIT ACTION
        // ======================================

        ActionType actionType = newEnabled
                ? ActionType.ACCOUNT_ENABLED
                : ActionType.ACCOUNT_DISABLED;

        String previousValue = previousEnabled
                ? "ENABLED"
                : "DISABLED";

        String newValue = newEnabled
                ? "ENABLED"
                : "DISABLED";

        // ======================================
        // RECORD AUDIT EVENT
        // ======================================

        auditRepository.save(
                new AdminAuditLog(
                        admin.getId(),
                        admin.getEmail(),
                        savedUser.getId(),
                        savedUser.getEmail(),
                        actionType,
                        previousValue,
                        newValue));

        return toUserResponse(savedUser);
    }

    // ==========================================
    // LIST ADMIN AUDIT HISTORY
    // GET /api/admin/audit-logs
    // ==========================================

    @GetMapping("/audit-logs")
    @Transactional(readOnly = true)
    public AdminAuditLogPageResponse getAuditLogs(
            @RequestParam(defaultValue = "0") int page,

            @RequestParam(defaultValue = "20") int size,

            @AuthenticationPrincipal Jwt jwt) {
        requireAdmin(jwt);

        if (page < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page must be zero or greater");
        }

        if (size < 1 || size > 100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Page size must be between 1 and 100");
        }

        Page<AdminAuditLog> result = auditRepository
                .findAllByOrderByCreatedAtDescIdDesc(
                        PageRequest.of(
                                page,
                                size));

        List<AdminAuditLogResponse> entries = result.getContent()
                .stream()
                .map(this::toAuditResponse)
                .toList();

        return new AdminAuditLogPageResponse(
                entries,
                result.getTotalElements(),
                result.getNumber(),
                result.getSize(),
                result.hasNext());
    }

    // ==========================================
    // REQUIRE AUTHENTICATED ADMIN
    // ==========================================

    private AppUser requireAdmin(Jwt jwt) {
        if (jwt == null ||
                jwt.getSubject() == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required");
        }

        final Long adminId;

        try {
            adminId = Long.valueOf(
                    jwt.getSubject());

            if (adminId <= 0) {
                throw new NumberFormatException();
            }

        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid authentication token");
        }

        AppUser admin = userRepository
                .findById(adminId)
                .orElseThrow(
                        () -> new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Authenticated user not found"));

        if (!admin.isEnabled()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Account is disabled");
        }

        // Verify the current database role.

        if (admin.getRole() != Role.ADMIN) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Administrator access is required");
        }

        return admin;
    }

    // ==========================================
    // FIND USER
    // ==========================================

    private AppUser requireTarget(Long userId) {
        if (userId == null ||
                userId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid user ID");
        }

        return userRepository
                .findById(userId)
                .orElseThrow(
                        () -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "User not found"));
    }

    // ==========================================
    // PROTECT ADMIN ACCOUNTS
    // ==========================================

    private void preventProtectedAccountChange(
            AppUser admin,
            AppUser target) {
        if (admin.getId().equals(
                target.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You cannot modify your own account");
        }

        if (target.getRole() == Role.ADMIN) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Administrator accounts are protected");
        }
    }

    // ==========================================
    // CHECK ACTIVE PROJECT MEMBERSHIPS
    // ==========================================

    private boolean hasActiveProjectMembership(
            Long userId) {
        Long count = entityManager.createQuery(
                """
                        select count(member)
                        from ProjectMember member
                        where member.user.id = :userId
                          and member.active = true
                        """,
                Long.class)
                .setParameter("userId", userId)
                .getSingleResult();

        return count > 0;
    }

    // ==========================================
    // USER RESPONSE
    // ==========================================

    private AdminUserResponse toUserResponse(
            AppUser user) {
        return new AdminUserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole().name(),
                user.isEnabled());
    }

    // ==========================================
    // AUDIT RESPONSE
    // ==========================================

    private AdminAuditLogResponse toAuditResponse(
            AdminAuditLog log) {
        return new AdminAuditLogResponse(
                log.getId(),
                log.getActorUserId(),
                log.getActorEmail(),
                log.getTargetUserId(),
                log.getTargetEmail(),
                log.getActionType(),
                log.getPreviousValue(),
                log.getNewValue(),
                log.getCreatedAt());
    }
}
