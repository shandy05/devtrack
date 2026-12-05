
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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "defect_comments")
public class DefectComment {

    // ==========================================
    // PRIMARY KEY
    // ==========================================

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    // ==========================================
    // ASSOCIATED DEFECT
    // ==========================================

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "defect_id", nullable = false)
    private Defect defect;

    // ==========================================
    // COMMENT AUTHOR
    // ==========================================

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    private AppUser author;

    // ==========================================
    // COMMENT CONTENT
    // ==========================================

    @Column(name = "body", nullable = false, columnDefinition = "TEXT")
    private String body;

    // ==========================================
    // CREATION TIMESTAMP
    // ==========================================

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    // ==========================================
    // LAST UPDATE TIMESTAMP
    // ==========================================

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    // ==========================================
    // LAST CONTENT EDIT TIMESTAMP
    // ==========================================

    @Column(name = "edited_at")
    private OffsetDateTime editedAt;

    // ==========================================
    // SOFT DELETION TIMESTAMP
    // ==========================================

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    // ==========================================
    // OPTIMISTIC LOCKING
    // ==========================================

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    // ==========================================
    // CONSTRUCTOR
    // ==========================================

    public DefectComment() {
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

    public Defect getDefect() {
        return defect;
    }

    public AppUser getAuthor() {
        return author;
    }

    public String getBody() {
        return body;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public OffsetDateTime getEditedAt() {
        return editedAt;
    }

    public OffsetDateTime getDeletedAt() {
        return deletedAt;
    }

    public Long getVersion() {
        return version;
    }

    // ==========================================
    // SETTERS
    // ==========================================

    public void setDefect(Defect defect) {
        this.defect = defect;
    }

    public void setAuthor(AppUser author) {
        this.author = author;
    }

    public void setBody(String body) {
        this.body = body;
    }

    public void setEditedAt(
            OffsetDateTime editedAt) {
        this.editedAt = editedAt;
    }

    public void setDeletedAt(
            OffsetDateTime deletedAt) {
        this.deletedAt = deletedAt;
    }
}
