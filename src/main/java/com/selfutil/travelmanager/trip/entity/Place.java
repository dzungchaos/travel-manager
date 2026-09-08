package com.selfutil.travelmanager.trip.entity;

import com.selfutil.travelmanager.trip.entity.enums.PlaceSource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

/**
 * Layer: entity (JPA, table {@code trip_service.place}). A place visited or planned during
 * a trip — either entered directly by a user ({@link PlaceSource#MANUAL}) or created as a
 * side effect of logging an expense with a new place attached ({@link PlaceSource#EXPENSE},
 * see {@code PlaceService#createFromExpense}). No lat/lng is stored — {@link #googleMapsUrl}
 * is the only location data, per docs/CLAUDE.md §6.5 ("không cần lưu lat/lng riêng").
 */
@Entity
@Table(name = "place")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Place {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The trip this place belongs to. */
    @Column(name = "trip_id", nullable = false)
    private Long tripId;

    /** Display name of the place, e.g. "Hồ Xuân Hương". Required, max 200 chars. */
    @Column(nullable = false, length = 200)
    private String name;

    /** Optional free-text note about the place (e.g. "Đi dạo buổi sáng"). Nullable, max 1000 chars. */
    @Column(length = 1000)
    private String note;

    /** A Google Maps URL the client renders as a clickable link. Required, max 1000 chars; not validated as a well-formed URL (trusted low-stakes input, per docs/CLAUDE.md §6.5). */
    @Column(name = "google_maps_url", nullable = false, length = 1000)
    private String googleMapsUrl;

    /** Whether this row was entered directly on the Places tab ({@link PlaceSource#MANUAL}) or created while logging an expense ({@link PlaceSource#EXPENSE}). Affects which timestamp {@code PlaceService#filter} uses for date filtering. */
    @Enumerated(EnumType.STRING)
    @Column(name = "created_from", nullable = false, length = 20)
    private PlaceSource createdFrom;

    /** Set once on insert by {@link #onCreate}; never changes. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Refreshed on every update by {@link #onUpdate}. No edit-place endpoint exists yet, so in practice this only ever equals {@link #createdAt}. */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * JPA lifecycle callback: stamps {@link #createdAt}/{@link #updatedAt} to "now" and
     * defaults {@link #createdFrom} to {@link PlaceSource#MANUAL} if the caller didn't set
     * it (belt-and-suspenders — {@code PlaceService} always sets it explicitly, but this
     * keeps the entity itself safe against a missing value from any other code path).
     */
    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.createdFrom == null) {
            this.createdFrom = PlaceSource.MANUAL;
        }
    }

    /** JPA lifecycle callback: refreshes {@link #updatedAt} right before every UPDATE. */
    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
