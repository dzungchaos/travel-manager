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
 * Layer: entity (JPA, table {@code trip_service.settlement_payment}, migration V8). A
 * confirmed real-world payment between two trip members, recorded outside the expense
 * ledger -- created only via {@code SettlementService#confirmPayment}, never edited or
 * deleted. {@link com.selfutil.travelmanager.trip.service.SettlementService} nets these
 * against each member's computed balance (not against a specific from/to pair, since the
 * netting algorithm's pairing is not stable across recomputation -- see SettlementService,
 * and trip-service/CLAUDE.md section 7.3 for the full design rationale).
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

    /** The trip this payment was confirmed in. DB-level {@code ON DELETE CASCADE} to {@code trip} (migration V8). */
    @Column(name = "trip_id", nullable = false)
    private Long tripId;

    /** References user_service.users(id) logically -- no cross-schema FK, per docs/CLAUDE.md section 4.2. The debtor -- whoever paid in real life. */
    @Column(name = "from_user_id", nullable = false)
    private Long fromUserId;

    /** The trip member who confirmed receipt -- only they may create this record, since the confirming controller always uses the caller's own JWT-derived id here, never a client-supplied value. */
    @Column(name = "to_user_id", nullable = false)
    private Long toUserId;

    /** How much was paid -- always the full amount owed at confirmation time (no partial payments; see {@code SettlementController#confirmPayment}), in the trip's default currency. */
    @Column(nullable = false)
    private BigDecimal amount;

    /** Set once on insert by {@link #onCreate}; never changes. */
    @Column(name = "confirmed_at", nullable = false, updatable = false)
    private Instant confirmedAt;

    /** JPA lifecycle callback: stamps {@link #confirmedAt} to "now" right before insert. */
    @PrePersist
    void onCreate() {
        this.confirmedAt = Instant.now();
    }
}
