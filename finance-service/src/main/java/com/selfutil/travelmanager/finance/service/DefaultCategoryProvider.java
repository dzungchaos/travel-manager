package com.selfutil.travelmanager.finance.service;

import com.selfutil.travelmanager.finance.entity.Category;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Service-layer helper: builds the starter set of 10 categories a brand-new user gets, used by
 * {@link CategoryService#listCategories} on a user's first call to {@code GET
 * /api/v1/finance/categories}. Split out from {@code CategoryService} so the seed list is one
 * obvious place to edit (and can be swapped for a config-driven or locale-aware provider later)
 * rather than a literal buried in service logic.
 */
@Component
public class DefaultCategoryProvider {

    /**
     * One starter category definition.
     *
     * @param name display name shown to the user, in Vietnamese (this app's only supported UI
     *             language today).
     * @param kind income or expense bucket.
     * @param icon MaterialCommunityIcons name, matching the mobile client's icon set — see {@link
     *             Category#getIcon()}.
     */
    private record Seed(String name, TransactionKind kind, String icon) {
    }

    /** The fixed starter set: 7 expense categories, then 3 income categories, seeded in this
     * order for every new user. */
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

    /**
     * Builds one fresh, unpersisted {@link Category} entity per seed, each with a newly generated
     * id and owned by {@code userId}. Callers are responsible for persisting the result (see
     * {@link CategoryService#listCategories}, which does so with {@code saveAll}).
     *
     * @param userId the user these starter categories will belong to.
     * @return 10 new {@link Category} instances, not yet saved.
     */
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
