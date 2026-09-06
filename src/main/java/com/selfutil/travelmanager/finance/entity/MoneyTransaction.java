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
 * One income or expense entry. Named MoneyTransaction rather than Transaction to avoid colliding
 * with the JPA/Spring `Transaction` concept in reader's heads (and with SQL's reserved word).
 */
@Entity
@Table(name = "money_transaction")
public class MoneyTransaction extends SyncableEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 16)
    private TransactionKind kind;

    /** BigDecimal, not double — money must not accumulate binary-floating-point error. */
    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 8)
    private String currency;

    /** Plain id rather than a JPA association: deliberately no FK, because sync can deliver a
     * transaction before the category it points at (see V1 migration). */
    @Column(name = "category_id")
    private UUID categoryId;

    /** When the money actually moved — distinct from createdAt (when it was entered). */
    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "note", length = 500)
    private String note;

    public TransactionKind getKind() {
        return kind;
    }

    public void setKind(TransactionKind kind) {
        this.kind = kind;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(UUID categoryId) {
        this.categoryId = categoryId;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(Instant occurredAt) {
        this.occurredAt = occurredAt;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
