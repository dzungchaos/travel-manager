package com.selfutil.travelmanager.trip.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Layer: entity (JPA, table {@code trip_service.trip_note}). A free-form note attached to a
 * trip — e.g. a Google Photos folder link, or a short remark like "chuyến này vui". No
 * structure beyond a length cap: not parsed, not typed, not validated as a URL — see
 * trip-service/CLAUDE.md §7.1. Any trip member can create, view, or delete any note
 * regardless of {@link #createdBy} — there is no "note owner" permission concept, consistent
 * with this app's low-friction trust model for a family/friends group (docs/CLAUDE.md §8).
 */
@Entity
@Table(name = "trip_note")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TripNote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The trip this note belongs to. DB-level {@code ON DELETE CASCADE} to {@code trip} (see migration V7), so notes are cleaned up automatically if a trip is ever deleted at the DB level. */
    @Column(name = "trip_id", nullable = false)
    private Long tripId;

    /** The note text itself. Required, max 2000 chars, no other structure enforced. */
    @Column(nullable = false, length = 2000)
    private String content;

    /** References user_service.users(id) logically — no cross-schema FK, per docs/CLAUDE.md §4.2. Recorded for display ("who wrote this") only — carries no special deletion/edit rights, since any member can delete any note. */
    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    /** Set once on insert by {@link #onCreate}; never changes (notes have no edit endpoint, only create/list/delete). */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** JPA lifecycle callback: stamps {@link #createdAt} to "now" right before insert. */
    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }
}
