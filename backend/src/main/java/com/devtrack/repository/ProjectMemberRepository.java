
package com.devtrack.repository;

import com.devtrack.entity.ProjectMember;
import com.devtrack.enums.ProjectMemberRole;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProjectMemberRepository
        extends JpaRepository<ProjectMember, Long> {

    // Find an existing membership, including inactive ones.
    Optional<ProjectMember> findByProject_IdAndUser_Id(
            Long projectId,
            Long userId);

    // Check whether a user is an active project member.
    boolean existsByProject_IdAndUser_IdAndActiveTrue(
            Long projectId,
            Long userId);

    // List all active members of a project.
    List<ProjectMember> findByProject_IdAndActiveTrue(
            Long projectId);

    // List active project memberships for a user.
    List<ProjectMember> findByUser_IdAndActiveTrue(
            Long userId);

    // Check membership with a particular project role.
    boolean existsByProject_IdAndUser_IdAndMemberRoleAndActiveTrue(
            Long projectId,
            Long userId,
            ProjectMemberRole memberRole);

    // Count active members in a project.
    long countByProject_IdAndActiveTrue(
            Long projectId);
}
