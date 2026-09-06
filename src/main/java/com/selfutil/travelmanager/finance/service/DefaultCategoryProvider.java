package com.selfutil.travelmanager.finance.service;

import com.selfutil.travelmanager.finance.entity.Category;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * The starter categories a brand-new user gets. Split out from CategoryService so the seed list
 * is one obvious place to edit (and can be swapped for a config-driven or locale-aware provider
 * later) rather than a literal buried in service logic.
 */
@Component
public class DefaultCategoryProvider {

    /** Icon names are @expo/vector-icons MaterialCommunityIcons, matching the mobile client. */
    private record Seed(String name, TransactionKind kind, String icon) {
    }

    private static final List<Seed> SEEDS = List.of(
            new Seed("Ăn uống", TransactionKind.EXPENSE, "silverware-fork-knife"),
            new Seed("Đi lại", TransactionKind.EXPENSE, "bus"),
            new Seed("Mua sắm", TransactionKind.EXPENSE, "cart-outline"),
            new Seed("Hoá đơn", TransactionKind.EXPENSE, "file-document-outline"),
            new Seed("Sức khoẻ", TransactionKind.EXPENSE, "heart-pulse"),
            new Seed("Giải trí", TransactionKind.EXPENSE, "gamepad-variant-outline"),
            new Seed("Khác", TransactionKind.EXPENSE, "dots-horizontal"),
            new Seed("Lương", TransactionKind.INCOME, "cash-multiple"),
            new Seed("Thưởng", TransactionKind.INCOME, "gift-outline"),
            new Seed("Thu khác", TransactionKind.INCOME, "wallet-outline"));

    public List<Category> createFor(Long userId) {
        return SEEDS.stream().map(seed -> {
            Category category = new Category();
            category.setId(UUID.randomUUID());
            category.setUserId(userId);
            category.setName(seed.name());
            category.setKind(seed.kind());
            category.setIcon(seed.icon());
            return category;
        }).toList();
    }
}
