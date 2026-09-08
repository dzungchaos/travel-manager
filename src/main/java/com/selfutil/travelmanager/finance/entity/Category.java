package com.selfutil.travelmanager.finance.entity;

import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * Entity layer: a user-defined spending/income bucket (e.g. "Ăn uống", "Lương"). Strictly
 * per-user — two users never share or see each other's categories, and there is no notion of a
 * global/shared category. Maps to table {@code finance_service.category}.
 *
 * <p>Inherits the sync scaffolding ({@code id}, {@code userId}, {@code updatedAt}, {@code
 * clientUpdatedAt}, {@code deletedAt}) from {@link SyncableEntity} — see that class for the
 * two-timestamp design this relies on. A {@link com.selfutil.travelmanager.finance.entity.MoneyTransaction}
 * refers to a category only by id ({@link MoneyTransaction#getCategoryId()}), never by a JPA
 * association, so deleting a category never has to touch existing transactions.
 */
@Entity
@Table(name = "category")
public class Category extends SyncableEntity {

    /**
     * Display name the user typed, e.g. "Ăn uống". Required, at most 100 characters (enforced by
     * {@code CategoryRequest} on the write side and mirrored by the {@code VARCHAR(100)} column).
     */
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    /**
     * Whether this category buckets income or expense entries. Required. A {@link
     * MoneyTransaction} may only reference a category whose {@code kind} matches the
     * transaction's own kind — enforced in {@code CategoryService#isUsableCategory}, called from
     * {@code TransactionService#apply} on every create/update — because letting an expense point
     * at an income category (or vice versa) would silently corrupt every income/expense report
     * built from it.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 16)
    private TransactionKind kind;

    /**
     * Icon identifier chosen by the client, e.g. {@code "silverware-fork-knife"}. Nullable, at
     * most 64 characters. Stored as an opaque string (a MaterialCommunityIcons name from
     * {@code @expo/vector-icons}, matching the mobile client's icon set) so the backend never
     * needs to know the catalogue of valid icons — adding a new icon on the client requires no
     * backend change.
     */
    @Column(name = "icon", length = 64)
    private String icon;

    /** @return the category's display name. */
    public String getName() {
        return name;
    }

    /** @param name display name, at most 100 characters; should already be trimmed by the caller. */
    public void setName(String name) {
        this.name = name;
    }

    /** @return whether this category is for income or expense entries. */
    public TransactionKind getKind() {
        return kind;
    }

    /** @param kind income or expense; must match the kind of any transaction that references this category. */
    public void setKind(TransactionKind kind) {
        this.kind = kind;
    }

    /** @return the client-chosen icon name, or {@code null} if none was set. */
    public String getIcon() {
        return icon;
    }

    /** @param icon opaque icon identifier understood by the client, at most 64 characters; may be {@code null}. */
    public void setIcon(String icon) {
        this.icon = icon;
    }
}
