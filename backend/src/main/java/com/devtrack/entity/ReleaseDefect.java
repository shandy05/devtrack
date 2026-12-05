
package com.devtrack.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "release_defects", uniqueConstraints = {
        @UniqueConstraint(name = "uq_release_defects_release_defect", columnNames = {
                "release_id",
                "defect_id"
        })
})
public class ReleaseDefect {

    // ==========================================
    // PRIMARY KEY
    // ==========================================

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    // ==========================================
    // RELEASE RELATIONSHIP
    // ==========================================

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "release_id", nullable = false)
    private ProjectRelease release;

    // ==========================================
    // DEFECT RELATIONSHIP
    // ==========================================

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "defect_id", nullable = false)
    private Defect defect;

    // ==========================================
    // USER WHO LINKED THE DEFECT
    // ==========================================

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "linked_by_id", nullable = false)
    private AppUser linkedBy;

    // ==========================================
    // ASSOCIATION TIMESTAMP
    // ==========================================

    @Column(name = "linked_at", nullable = false, updatable = false)
    private OffsetDateTime linkedAt;

    // ==========================================
    // CONSTRUCTOR
    // ==========================================

    public ReleaseDefect() {
    }

    // ==========================================
    // JPA LIFECYCLE
    // ==========================================

    @PrePersist
    protected void onCreate() {

        if (linkedAt == null) {
            linkedAt = OffsetDateTime.now(
                    ZoneOffset.UTC);
        }
    }

    // ==========================================
    // GETTERS
    // ==========================================

    public Long getId() {
        return id;
    }

    public ProjectRelease getRelease() {
        return release;
    }

    public Defect getDefect() {
        return defect;
    }

    public AppUser getLinkedBy() {
        return linkedBy;
    }

    public OffsetDateTime getLinkedAt() {
        return linkedAt;
    }

    // ==========================================
    // SETTERS
    // ==========================================

    public void setRelease(
            ProjectRelease release) {
        this.release = release;
    }

    public void setDefect(Defect defect) {
        this.defect = defect;
    }

    public void setLinkedBy(AppUser linkedBy) {
        this.linkedBy = linkedBy;
    }
}
