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
 * Layer: entity (JPA, table {@code trip_service.trip_member}). Join row marking one user
 * as a member of one trip. Membership is the sole authorization mechanism in this service:
 * {@link com.selfutil.travelmanager.trip.service.TripAccessGuard} checks for a matching row
 * here before allowing any read/write on a trip's expenses, places, notes, or settlement.
 */
@Entity
@Table(name = "trip_member")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TripMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The trip this membership belongs to. */
    @Column(name = "trip_id", nullable = false)
    private Long tripId;

    /** References user_service.users(id) logically — no cross-schema FK. The member's own user id (not a row id from any local user table, since this service doesn't own user data). */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** Set once on insert by {@link #onCreate}; never changes. */
    @Column(name = "joined_at", nullable = false, updatable = false)
    private Instant joinedAt;

    /** JPA lifecycle callback: stamps {@link #joinedAt} to "now" right before insert. */
    @PrePersist
    void onCreate() {
        this.joinedAt = Instant.now();
    }
}
