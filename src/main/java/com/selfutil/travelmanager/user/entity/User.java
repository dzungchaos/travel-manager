package com.selfutil.travelmanager.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * JPA entity (layer: entity) mapped to {@code user_service.users} — a registered account.
 * This is the sole owner of user identity in the whole travel-manager system: trip-service and
 * gateway-service only ever reference a user by numeric id (a "logical FK", no real foreign key
 * across schemas — see docs/CLAUDE.md §4.2) and resolve display names via
 * {@code PublicUserController}.
 *
 * <p>Getters/setters/constructors/builder are Lombok-generated ({@code @Getter @Setter
 * @NoArgsConstructor @AllArgsConstructor @Builder}); {@code @PrePersist}/{@code @PreUpdate}
 * hooks below maintain the audit timestamps.
 */
@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    /** Surrogate primary key, DB-generated ({@code IDENTITY}). */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Login identifier. Unique across all users (enforced at the DB level); must match
     * {@code ^[0-9+][0-9]{7,14}$} at the API boundary ({@code RegisterRequest}). Never changes
     * after registration — there is no "change phone number" flow in this app.
     */
    @Column(name = "phone_number", nullable = false, unique = true, length = 20)
    private String phoneNumber;

    /**
     * One-way BCrypt hash of the password (see {@code SecurityConfig#passwordEncoder}) — never
     * the plain-text password. Not nullable; never logged or returned by any endpoint/DTO.
     */
    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    /**
     * User-chosen display name shown to friends/trip members. Max 100 chars (enforced by
     * {@code UpdateProfileRequest}/{@code RegisterRequest} validation); not required to be
     * unique — {@code FriendService} handles the case where a friend-request-by-name lookup
     * matches more than one user.
     */
    @Column(name = "display_name", nullable = false, length = 100)
    private String displayName;

    /**
     * Optional URL to an avatar image. Nullable — this app does not host image uploads, only
     * stores a URL the client provides (e.g. from an external image host). Max 500 chars.
     */
    @Column(name = "avatar_url", length = 500)
    private String avatarUrl;

    /** Set once on insert by {@link #onCreate()}; immutable afterward ({@code updatable = false}). */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Refreshed on every update by {@link #onUpdate()} (profile edits, password changes/resets). */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** JPA lifecycle callback: stamps both timestamps to "now" right before the initial insert. */
    @jakarta.persistence.PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** JPA lifecycle callback: refreshes {@link #updatedAt} to "now" right before every update. */
    @jakarta.persistence.PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
