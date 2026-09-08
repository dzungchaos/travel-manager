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

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A confirmed real-world payment between two trip members, recorded outside the expense
 * ledger. {@link com.selfutil.travelmanager.trip.service.SettlementService} nets these
 * against each member's computed balance (not against a specific from/to pair, since the
 * netting algorithm's pairing is not stable across recomputation — see SettlementService).
 */
@Entity
@Table(name = "settlement_payment")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SettlementPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "trip_id", nullable = false)
    private Long tripId;

    /** References user_service.users(id) logically — no cross-schema FK, per docs/CLAUDE.md §4.2. */
    @Column(name = "from_user_id", nullable = false)
    private Long fromUserId;

    /** The trip member who confirmed receipt — only they may create this record. */
    @Column(name = "to_user_id", nullable = false)
    private Long toUserId;

    @Column(nullable = false)
    private BigDecimal amount;

    @Column(name = "confirmed_at", nullable = false, updatable = false)
    private Instant confirmedAt;

    @PrePersist
    void onCreate() {
        this.confirmedAt = Instant.now();
    }
}
