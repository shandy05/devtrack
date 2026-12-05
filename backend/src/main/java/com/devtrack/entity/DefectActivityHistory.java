
package com.devtrack.entity;

import com.devtrack.enums.DefectActivityType;
import com.devtrack.enums.DefectStatus;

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
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "defect_activity_history")
public class DefectActivityHistory {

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
    // USER WHO PERFORMED THE ACTION
    // ==========================================

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false)
    private AppUser actor;

    // ==========================================
    // ACTIVITY TYPE
    // ==========================================

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 30)
    private DefectActivityType eventType;

    // ==========================================
    // PREVIOUS DEFECT STATUS
    // ==========================================

    @Enumerated(EnumType.STRING)
    @Column(name = "old_status", length = 20)
    private DefectStatus oldStatus;

    // ==========================================
    // NEW DEFECT STATUS
    // ==========================================

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", length = 20)
    private DefectStatus newStatus;

    // ==========================================
    // PREVIOUS ASSIGNED DEVELOPER
    // ==========================================

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "old_assignee_id")
    private AppUser oldAssignee;

    // ==========================================
    // NEW ASSIGNED DEVELOPER
    // ==========================================

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "new_assignee_id")
    private AppUser newAssignee;

    // ==========================================
    // ACTIVITY TIMESTAMP
    // ==========================================

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private OffsetDateTime occurredAt;

    // ==========================================
    // CONSTRUCTORS
    // ==========================================

    public DefectActivityHistory() {
    }

    // ==========================================
    // JPA LIFECYCLE CALLBACK
    // ==========================================

    @PrePersist
    protected void onCreate() {

        if (occurredAt == null) {

            occurredAt = OffsetDateTime.now(
                    ZoneOffset.UTC);
        }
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

    public AppUser getActor() {
        return actor;
    }

    public DefectActivityType getEventType() {
        return eventType;
    }

    public DefectStatus getOldStatus() {
        return oldStatus;
    }

    public DefectStatus getNewStatus() {
        return newStatus;
    }

    public AppUser getOldAssignee() {
        return oldAssignee;
    }

    public AppUser getNewAssignee() {
        return newAssignee;
    }

    public OffsetDateTime getOccurredAt() {
        return occurredAt;
    }

    // ==========================================
    // SETTERS
    // ==========================================

    public void setDefect(Defect defect) {
        this.defect = defect;
    }

    public void setActor(AppUser actor) {
        this.actor = actor;
    }

    public void setEventType(
            DefectActivityType eventType) {
        this.eventType = eventType;
    }

    public void setOldStatus(
            DefectStatus oldStatus) {
        this.oldStatus = oldStatus;
    }

    public void setNewStatus(
            DefectStatus newStatus) {
        this.newStatus = newStatus;
    }

    public void setOldAssignee(
            AppUser oldAssignee) {
        this.oldAssignee = oldAssignee;
    }

    public void setNewAssignee(
            AppUser newAssignee) {
        this.newAssignee = newAssignee;
    }

    public void setOccurredAt(
            OffsetDateTime occurredAt) {
        this.occurredAt = occurredAt;
    }
}
