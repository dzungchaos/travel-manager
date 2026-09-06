package com.selfutil.travelmanager.finance.entity;

import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** A user-defined bucket ("Ăn uống", "Lương"...). Per-user, so two people never share or see
 * each other's categories. */
@Entity
@Table(name = "category")
public class Category extends SyncableEntity {

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 16)
    private TransactionKind kind;

    /** MaterialCommunityIcons name, chosen by the client; stored as an opaque string so adding
     * icons never needs a backend change. */
    @Column(name = "icon", length = 64)
    private String icon;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public TransactionKind getKind() {
        return kind;
    }

    public void setKind(TransactionKind kind) {
        this.kind = kind;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }
}
