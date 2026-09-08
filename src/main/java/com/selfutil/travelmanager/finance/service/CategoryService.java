package com.selfutil.travelmanager.finance.service;

import com.selfutil.travelmanager.finance.dto.request.CategoryRequest;
import com.selfutil.travelmanager.finance.dto.response.CategoryResponse;
import com.selfutil.travelmanager.finance.entity.Category;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import com.selfutil.travelmanager.finance.exception.CategoryNotFoundException;
import com.selfutil.travelmanager.finance.repository.CategoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Service layer: plain CRUD for categories, called from {@code CategoryController} — the
 * endpoints the web-app's "Chi tiêu cá nhân" category screen and the mobile-app's online-CRUD
 * fallback both use directly (as opposed to the offline batch path in {@link SyncService}, which
 * writes categories through its own merge logic against the same repository).
 */
@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final DefaultCategoryProvider defaultCategoryProvider;

    /**
     * @param categoryRepository      storage for categories.
     * @param defaultCategoryProvider supplies the starter set seeded for a brand-new user; see
     *                                {@link #listCategories}.
     */
    public CategoryService(CategoryRepository categoryRepository, DefaultCategoryProvider defaultCategoryProvider) {
        this.categoryRepository = categoryRepository;
        this.defaultCategoryProvider = defaultCategoryProvider;
    }

    /**
     * Lists the caller's active (non-deleted) categories, called from {@code GET
     * /api/v1/finance/categories}.
     *
     * @param userId authenticated user id.
     * @return the user's active categories, ordered by name; freshly seeded defaults (via
     * {@link #ensureDefaultCategoriesSeeded}) if this is the user's first call.
     */
    @Transactional
    public List<CategoryResponse> listCategories(Long userId) {
        ensureDefaultCategoriesSeeded(userId);
        return categoryRepository.findByUserIdAndDeletedAtIsNullOrderByNameAsc(userId).stream()
                .map(CategoryResponse::from)
                .toList();
    }

    /**
     * Seeds a starter set of categories for {@code userId} if they have none at all yet — so a
     * new user isn't dropped into an empty picker with no idea what to type. Idempotent — it only
     * fires when the user has no categories at all ({@link CategoryRepository#existsByUserId}
     * counts soft-deleted rows too), so a user who deliberately deleted every category doesn't
     * get them resurrected on next login.
     *
     * <p>Called both from {@link #listCategories} (the web-app / mobile-app online-CRUD path) and
     * from {@code SyncService#sync} (mobile-app's offline-first path) — a mobile-only user who
     * never opens web-app and never hits the plain CRUD endpoint would otherwise never get
     * defaults seeded, since {@code SyncService}'s pull reads the repository directly and used to
     * bypass this method entirely. Both call sites must seed before reading, not after, so a
     * first-ever call already sees the defaults it just created.
     *
     * @param userId authenticated user id to seed defaults for.
     */
    @Transactional
    public void ensureDefaultCategoriesSeeded(Long userId) {
        if (!categoryRepository.existsByUserId(userId)) {
            categoryRepository.saveAll(defaultCategoryProvider.createFor(userId));
        }
    }

    /**
     * Creates a new category, called from {@code POST /api/v1/finance/categories}.
     *
     * @param userId  authenticated user id; becomes the new row's owner.
     * @param request name, kind, and optional icon for the new category.
     * @return the created category.
     */
    @Transactional
    public CategoryResponse createCategory(Long userId, CategoryRequest request) {
        Category category = new Category();
        category.setId(UUID.randomUUID());
        category.setUserId(userId);
        apply(category, request);
        return CategoryResponse.from(categoryRepository.save(category));
    }

    /**
     * Updates an existing category, called from {@code PUT /api/v1/finance/categories/{id}}.
     *
     * @param userId     authenticated user id; the category must belong to this user.
     * @param categoryId id of the category to update.
     * @param request    new name, kind, and icon to apply.
     * @return the updated category.
     * @throws CategoryNotFoundException if no category with this id exists for this user; mapped
     *                                    to HTTP 404 by {@code GlobalExceptionHandler}.
     */
    @Transactional
    public CategoryResponse updateCategory(Long userId, UUID categoryId, CategoryRequest request) {
        Category category = requireOwned(userId, categoryId);
        apply(category, request);
        return CategoryResponse.from(categoryRepository.save(category));
    }

    /**
     * Soft-deletes a category, called from {@code DELETE /api/v1/finance/categories/{id}}.
     * Existing transactions keep pointing at the id and simply render as uncategorised (see
     * {@code SummaryService#breakdown}) — rewriting history to "uncategorised" eagerly would
     * quietly change past reports the moment a category is deleted. Deleting an
     * already-deleted category is a silent no-op rather than an error, so a retried or
     * out-of-order client call is harmless.
     *
     * @param userId     authenticated user id; the category must belong to this user.
     * @param categoryId id of the category to delete.
     * @throws CategoryNotFoundException if no category with this id exists for this user; mapped
     *                                    to HTTP 404 by {@code GlobalExceptionHandler}.
     */
    @Transactional
    public void deleteCategory(Long userId, UUID categoryId) {
        Category category = requireOwned(userId, categoryId);
        if (!category.isDeleted()) {
            category.setDeletedAt(Instant.now());
            categoryRepository.save(category);
        }
    }

    /**
     * @param userId     owner to scope the lookup to.
     * @param categoryId id of the category to fetch.
     * @return the category, guaranteed to belong to {@code userId}.
     * @throws CategoryNotFoundException if no such category exists for this user.
     */
    private Category requireOwned(Long userId, UUID categoryId) {
        return categoryRepository.findByIdAndUserId(categoryId, userId)
                .orElseThrow(() -> new CategoryNotFoundException("Không tìm thấy danh mục"));
    }

    /**
     * Copies request fields onto {@code category} and bumps its sync watermark.
     *
     * @param category the entity being created or updated (mutated in place).
     * @param request  the new name/kind/icon.
     */
    private void apply(Category category, CategoryRequest request) {
        // An online edit is by definition the newest one this device knows about, so it must bump
        // clientUpdatedAt too — otherwise a stale edit queued offline could later out-rank it.
        category.setClientUpdatedAt(Instant.now());
        category.setName(request.name().trim());
        category.setKind(request.kind());
        category.setIcon(request.icon());
    }

    /**
     * Checks whether a category can legally be assigned to a transaction of the given kind:
     * exists, belongs to this user, is not soft-deleted, and its own {@code kind} matches. Used
     * by {@link TransactionService#apply(Long, com.selfutil.travelmanager.finance.entity.MoneyTransaction,
     * com.selfutil.travelmanager.finance.dto.request.TransactionRequest)} for the online CRUD
     * path and by {@link SyncService} for the offline sync path, so the "an expense category can
     * never be attached to an income entry" rule (and vice versa) is enforced identically on both
     * write paths from this one place — deliberately exposed here rather than leaking the
     * repository itself to callers outside this service.
     *
     * @param userId     owner to scope the lookup to.
     * @param categoryId id of the category being checked; assumed non-null by callers.
     * @param kind       the transaction kind the category must match.
     * @return {@code true} if the category exists, is owned by {@code userId}, is not deleted,
     * and its kind equals {@code kind}; {@code false} otherwise (including "does not exist").
     */
    @Transactional(readOnly = true)
    public boolean isUsableCategory(Long userId, UUID categoryId, TransactionKind kind) {
        return categoryRepository.findByIdAndUserId(categoryId, userId)
                .filter(category -> !category.isDeleted())
                .filter(category -> category.getKind() == kind)
                .isPresent();
    }
}
