package com.selfutil.travelmanager.trip.entity;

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

import java.math.BigDecimal;

/**
 * Layer: entity (JPA, table {@code trip_service.expense_split}). One member's share of one
 * {@link Expense} — how much of the total that member owes. The sum of all splits for an
 * expense always equals that expense's {@link Expense#getAmount()} exactly (enforced by
 * {@code ExpenseService} at creation: either the client's custom split amounts are validated
 * to sum correctly, or an equal split is computed with leftover cents distributed so the sum
 * always matches). No {@link #onCreate}/{@link #onUpdate} timestamps — splits are immutable
 * once created (no edit-split endpoint) and always read alongside their parent expense.
 */
@Entity
@Table(name = "expense_split")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExpenseSplit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The {@link Expense} this share belongs to. */
    @Column(name = "expense_id", nullable = false)
    private Long expenseId;

    /** trip_member.user_id of whoever owes this share. */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** This member's share of the expense total, in the expense's own {@link Expense#getCurrency()} (not yet converted — conversion happens in {@code SettlementService}). Always scale 2. */
    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;
}
