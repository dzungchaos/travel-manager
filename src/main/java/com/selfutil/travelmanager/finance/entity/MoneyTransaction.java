package com.selfutil.travelmanager.finance.entity;

import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Entity layer: one income or expense entry belonging to a single user. Maps to table
 * {@code finance_service.money_transaction}. Named {@code MoneyTransaction} rather than
 * {@code Transaction} to avoid colliding, in a reader's head, with the JPA/Spring {@code
 * Transaction} concept (and with SQL's reserved word).
 *
 * <p>Inherits the sync scaffolding ({@code id}, {@code userId}, {@code updatedAt}, {@code
 * clientUpdatedAt}, {@code deletedAt}) from {@link SyncableEntity} — see that class for the
 * two-timestamp design this relies on.
 */
@Entity
@Table(name = "money_transaction")
public class MoneyTransaction extends SyncableEntity {

    /**
     * Whether this entry is money coming in or going out. Required. Must match the {@code kind}
     * of {@link #categoryId}'s category when a category is set — enforced in {@code
     * TransactionService#apply} via {@code CategoryService#isUsableCategory}.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 16)
    private TransactionKind kind;

    /**
     * The amount, always positive (checked both by {@code @DecimalMin} on {@code
     * TransactionRequest} and by the {@code money_transaction_amount_check > 0} constraint in the
     * V1 migration — whether money was gained or lost is carried entirely by {@link #kind}, never
     * by the sign of this field). {@code BigDecimal}, not {@code double}: money must not
     * accumulate binary floating-point rounding error. Precision 19, scale 2.
     */
    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    /**
     * ISO-4217-style currency code the user typed or picked, e.g. {@code "VND"}, {@code "USD"}.
     * Required, at most 8 characters, normalised to upper-case by {@code
     * TransactionService#apply}. This service does not convert between currencies (no exchange
     * rate source), so {@code SummaryService} totals each currency separately rather than mixing
     * them into one number.
     */
    @Column(name = "currency", nullable = false, length = 8)
    private String currency;

    /**
     * Id of the {@link Category} this entry is filed under, or {@code null} for an uncategorised
     * entry. Deliberately a plain UUID column rather than a JPA {@code @ManyToOne} association —
     * there is no foreign-key constraint in the schema, because an offline device can sync a
     * transaction before the category it points at if the two pushes land out of order in the
     * same sync batch (see the V1 migration comment). A dangling or otherwise unusable id is
     * resolved to "uncategorised" at read time ({@code SummaryService}), not rejected.
     */
    @Column(name = "category_id")
    private UUID categoryId;

    /**
     * When the money actually moved, as chosen by the user — distinct from {@code
     * SyncableEntity#getCreatedAt()} (when the row was entered/recorded). Required; defaults to
     * "now" in {@code TransactionService#apply} when the client omits it. This is the field the
     * transaction list and monthly summary filter and sort by (see {@code
     * TransactionSpecifications}), not {@code createdAt}.
     */
    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    /** Free-text note, optional, at most 500 characters. */
    @Column(name = "note", length = 500)
    private String note;

    /** @return whether this entry is income or expense. */
    public TransactionKind getKind() {
        return kind;
    }

    /** @param kind income or expense; must match the referenced category's kind, if any. */
    public void setKind(TransactionKind kind) {
        this.kind = kind;
    }

    /** @return the transaction amount, always positive. */
    public BigDecimal getAmount() {
        return amount;
    }

    /** @param amount positive monetary amount; the sign is never used to mean "expense". */
    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    /** @return the currency code this amount is denominated in. */
    public String getCurrency() {
        return currency;
    }

    /** @param currency currency code, at most 8 characters; callers should upper-case it first. */
    public void setCurrency(String currency) {
        this.currency = currency;
    }

    /** @return the id of the category this entry is filed under, or {@code null} if uncategorised. */
    public UUID getCategoryId() {
        return categoryId;
    }

    /** @param categoryId category id, or {@code null} to leave the entry uncategorised. */
    public void setCategoryId(UUID categoryId) {
        this.categoryId = categoryId;
    }

    /** @return when the money actually moved, as chosen by the user. */
    public Instant getOccurredAt() {
        return occurredAt;
    }

    /** @param occurredAt when the money moved; required, never defaulted by the entity itself. */
    public void setOccurredAt(Instant occurredAt) {
        this.occurredAt = occurredAt;
    }

    /** @return the free-text note, or {@code null} if none was entered. */
    public String getNote() {
        return note;
    }

    /** @param note free text, at most 500 characters; may be {@code null}. */
    public void setNote(String note) {
        this.note = note;
    }
}
