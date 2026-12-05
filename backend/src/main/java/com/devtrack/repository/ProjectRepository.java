
package com.devtrack.repository;

import com.devtrack.entity.Project;
import com.devtrack.entity.ProjectMember;
import com.devtrack.enums.ProjectStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProjectRepository
        extends JpaRepository<Project, Long> {

    // Find a project by its unique key.
    Optional<Project> findByProjectKeyIgnoreCase(
            String projectKey);

    // Check for duplicate project keys.
    boolean existsByProjectKeyIgnoreCase(
            String projectKey);

    // Find projects created by a particular user.
    List<Project> findByCreatedBy_IdOrderByCreatedAtDesc(
            Long userId);

    // Find projects by lifecycle status.
    Page<Project> findByStatus(
            ProjectStatus status,
            Pageable pageable);

    // Check whether the user created a project.
    boolean existsByIdAndCreatedBy_Id(
            Long projectId,
            Long userId);

    // Administrator: retrieve all projects.
    @EntityGraph(attributePaths = { "createdBy" })
    List<Project> findAllByOrderByCreatedAtDesc();

    // Retrieve projects the user created or actively belongs to.
    @EntityGraph(attributePaths = { "createdBy" })
    @Query("""
            SELECT p
            FROM Project p
            WHERE p.createdBy.id = :userId
               OR EXISTS (
                   SELECT pm.id
                   FROM ProjectMember pm
                   WHERE pm.project = p
                     AND pm.user.id = :userId
                     AND pm.active = true
               )
            ORDER BY p.createdAt DESC
            """)
    List<Project> findAccessibleProjects(
            @Param("userId") Long userId);
}
