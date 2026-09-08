package com.selfutil.travelmanager.trip.entity;

import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;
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

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Layer: entity (JPA, table {@code trip_service.expense}). One expense logged against a
 * trip — who paid, how much, in what currency, and (via {@link ExpenseSplit} rows) how it's
 * divided among members. This is the sole input to {@code SettlementService}'s balance
 * computation: every expense credits {@link #paidBy} and debits each split's owner.
 */
@Entity
@Table(name = "expense")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Expense {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The trip this expense belongs to. */
    @Column(name = "trip_id", nullable = false)
    private Long tripId;

    /** What the expense was for, e.g. "Ăn tối nhà hàng". Required, max 200 chars. Also the input to {@code ExpenseCategorySuggestionService} when {@link #category} is omitted on creation. */
    @Column(nullable = false, length = 200)
    private String title;

    /** Total amount of the expense, in {@link #currency}. Always stored with scale 2 (cents), rounded {@code HALF_UP} on creation. Must be positive (validated at the DTO level, {@code >= 0.01}). */
    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    /** ISO 4217 currency code (e.g. {@code VND}, {@code USD}) this expense was actually paid in — may differ from the trip's {@code defaultCurrency} for foreign-currency trips; converted at settlement time. Always uppercase. */
    @Column(nullable = false, length = 3)
    private String currency;

    /** One of the 6 fixed categories. Defaults to {@link ExpenseCategory#KHAC} ("Khác") if never set — see {@link #onCreate} and {@code ExpenseCategorySuggestionService}. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExpenseCategory category;

    /** trip_member.user_id of whoever paid — must be a current member of the trip (validated by {@code ExpenseService} before save, not enforced by a DB FK). */
    @Column(name = "paid_by", nullable = false)
    private Long paidBy;

    /** When the expense actually happened (not when the row was created). Defaults to "now" at creation time if the client didn't supply one — see {@link #onCreate}. Used for the date-range filter on {@code GET /expenses} and to determine an {@link com.selfutil.travelmanager.trip.entity.enums.PlaceSource#EXPENSE}-sourced place's effective timestamp. */
    @Column(name = "spent_at", nullable = false)
    private Instant spentAt;

    /** Optional {@link Place} this expense is linked to; {@code null} if no place was attached. Logical reference only, no DB FK. */
    @Column(name = "place_id")
    private Long placeId;

    /** Set once on insert by {@link #onCreate}; never changes. */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Refreshed on every update by {@link #onUpdate}. No edit-expense endpoint exists yet, so in practice this only ever equals {@link #createdAt}. */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * JPA lifecycle callback: stamps {@link #createdAt}/{@link #updatedAt} to "now", and
     * fills in the two fields the create-expense flow allows the client to omit —
     * {@link #spentAt} defaults to "now" and {@link #category} defaults to
     * {@link ExpenseCategory#KHAC} — if a caller ever persists an {@code Expense} without
     * going through {@code ExpenseService}'s own (equivalent) fallback logic.
     */
    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.spentAt == null) {
            this.spentAt = now;
        }
        if (this.category == null) {
            this.category = ExpenseCategory.KHAC;
        }
    }

    /** JPA lifecycle callback: refreshes {@link #updatedAt} right before every UPDATE. */
    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
