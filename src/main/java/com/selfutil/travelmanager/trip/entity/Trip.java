package com.selfutil.travelmanager.trip.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Layer: entity (JPA, table {@code trip_service.trip}). A single trip — the root object
 * everything else in this service (members, expenses, places, notes, settlement payments)
 * hangs off of via a logical {@code trip_id} reference (no real FK across the other tables
 * beyond the DB-level ones declared in the Flyway migrations).
 */
@Entity
@Table(name = "trip")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Trip {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Trip name as entered by the creator, e.g. "Đà Lạt 2026". Required, max 200 chars (enforced by {@code CreateTripRequest}). */
    @Column(nullable = false, length = 200)
    private String name;

    /** First day of the trip. Required. Used (together with {@link #endDate}) for the date-range overlap filter on {@code GET /trips}. */
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    /** Last day of the trip. Required; not validated against {@link #startDate} at the entity level (validated in the create-trip request DTO/service if at all). */
    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    /** ISO 4217 currency code (e.g. {@code VND}, {@code USD}) that {@code SettlementService} converts every balance into when computing debts. Always uppercase (normalized on create). */
    @Column(name = "default_currency", nullable = false, length = 3)
    private String defaultCurrency;

    /** References user_service.users(id) logically — no cross-schema FK, per docs/CLAUDE.md §4.2. The user who created the trip; also auto-added as its first {@link TripMember}. */
    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    /** Set once on insert by {@link #onCreate}; never changes afterward. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Refreshed on every update by {@link #onUpdate}. Trip rows are rarely updated post-creation in the current feature set (no edit-trip endpoint yet), so this mostly just mirrors {@link #createdAt}. */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** JPA lifecycle callback: stamps {@link #createdAt} and {@link #updatedAt} to "now" right before the initial INSERT. */
    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** JPA lifecycle callback: refreshes {@link #updatedAt} right before every UPDATE. */
    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
