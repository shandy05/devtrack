
package com.devtrack.entity;

import com.devtrack.enums.ReleaseStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "project_releases", uniqueConstraints = {
        @UniqueConstraint(name = "uq_project_releases_project_version", columnNames = {
                "project_id",
                "version_label"
        })
})
public class ProjectRelease {

    // ==========================================
    // PRIMARY KEY
    // ==========================================

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    // ==========================================
    // PROJECT RELATIONSHIP
    // ==========================================

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    // ==========================================
    // RELEASE CREATOR
    // ==========================================

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_id", nullable = false)
    private AppUser createdBy;

    // ==========================================
    // RELEASE NAME
    // ==========================================

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    // ==========================================
    // VERSION LABEL
    // ==========================================

    @Column(name = "version_label", nullable = false, length = 64)
    private String versionLabel;

    // ==========================================
    // RELEASE DESCRIPTION
    // ==========================================

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    // ==========================================
    // RELEASE STATUS
    // ==========================================

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReleaseStatus status = ReleaseStatus.DRAFT;

    // ==========================================
    // PLANNED RELEASE TIMESTAMP
    // ==========================================

    @Column(name = "planned_release_at")
    private OffsetDateTime plannedReleaseAt;

    // ==========================================
    // ACTUAL RELEASE TIMESTAMP
    // ==========================================

    @Column(name = "released_at")
    private OffsetDateTime releasedAt;

    // ==========================================
    // AUDIT TIMESTAMPS
    // ==========================================

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    // ==========================================
    // OPTIMISTIC LOCKING
    // ==========================================

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    // ==========================================
    // CONSTRUCTOR
    // ==========================================

    public ProjectRelease() {
    }

    // ==========================================
    // JPA LIFECYCLE CALLBACKS
    // ==========================================

    @PrePersist
    protected void onCreate() {

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        if (createdAt == null) {
            createdAt = now;
        }

        if (updatedAt == null) {
            updatedAt = createdAt;
        }

        if (status == null) {
            status = ReleaseStatus.DRAFT;
        }
    }

    @PreUpdate
    protected void onUpdate() {

        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    // ==========================================
    // GETTERS
    // ==========================================

    public Long getId() {
        return id;
    }

    public Project getProject() {
        return project;
    }

    public AppUser getCreatedBy() {
        return createdBy;
    }

    public String getName() {
        return name;
    }

    public String getVersionLabel() {
        return versionLabel;
    }

    public String getDescription() {
        return description;
    }

    public ReleaseStatus getStatus() {
        return status;
    }

    public OffsetDateTime getPlannedReleaseAt() {
        return plannedReleaseAt;
    }

    public OffsetDateTime getReleasedAt() {
        return releasedAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }

    // ==========================================
    // SETTERS
    // ==========================================

    public void setProject(Project project) {
        this.project = project;
    }

    public void setCreatedBy(AppUser createdBy) {
        this.createdBy = createdBy;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setVersionLabel(String versionLabel) {
        this.versionLabel = versionLabel;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setStatus(ReleaseStatus status) {
        this.status = status;
    }

    public void setPlannedReleaseAt(
            OffsetDateTime plannedReleaseAt) {
        this.plannedReleaseAt = plannedReleaseAt;
    }

    public void setReleasedAt(
            OffsetDateTime releasedAt) {
        this.releasedAt = releasedAt;
    }
}
