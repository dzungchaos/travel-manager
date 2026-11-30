package com.selfutil.travelmanager.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * JPA entity (layer: entity) mapped to {@code user_service.friendship} — a directed edge from
 * the requester ({@link #userId}) to the target ({@link #friendId}), representing either a
 * pending friend request or (once accepted) a bidirectional friendship. There is exactly one row
 * per pair of users regardless of who ends up viewing it — {@code FriendService} queries with
 * {@code OR} across both columns to find "my" friendships (see
 * {@code FriendshipRepository.findAcceptedForUser}), rather than maintaining two rows.
 *
 * <p>Getters/setters/constructors/builder are Lombok-generated; {@code @PrePersist}/
 * {@code @PreUpdate} hooks below maintain the audit timestamps and default the initial status.
 */
@Entity
@Table(name = "friendship")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Friendship {

    /** Surrogate primary key, DB-generated ({@code IDENTITY}) — this is the {@code friendshipId}
     * used in the friends API (accept/reject/unfriend all take this id). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * The user who sent the friend request (logical FK to {@code User.id} — no DB-level foreign
     * key, per docs/CLAUDE.md §4.2 convention of cross-schema references being logical only,
     * though here both sides live in the same {@code user_service} schema so it is same-schema).
     * Never changes after creation.
     */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** The user the request was sent to (logical FK to {@code User.id}). Never changes after creation. */
    @Column(name = "friend_id", nullable = false)
    private Long friendId;

    /**
     * Current state of the relationship. See {@link FriendshipStatus} for the two possible
     * values. Defaulted to {@code PENDING} on insert by {@link #onCreate()} when not explicitly
     * set; flipped to {@code ACCEPTED} by {@code FriendService.acceptRequest}. A rejected request
     * or an unfriend action deletes the row entirely rather than storing a third status value.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private FriendshipStatus status;

    /** Set once on insert by {@link #onCreate()}; immutable afterward ({@code updatable = false}). */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Refreshed on every update by {@link #onUpdate()} — notably when a request is accepted. */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * JPA lifecycle callback: stamps both timestamps to "now" right before the initial insert,
     * and defaults {@link #status} to {@link FriendshipStatus#PENDING} when the caller (e.g. the
     * {@code Friendship.builder()} in {@code FriendService.sendRequest}) didn't set one
     * explicitly — a safety net so a status can never silently persist as {@code null}.
     */
    @jakarta.persistence.PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.status == null) {
            this.status = FriendshipStatus.PENDING;
        }
    }

    /** JPA lifecycle callback: refreshes {@link #updatedAt} to "now" right before every update. */
    @jakarta.persistence.PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
