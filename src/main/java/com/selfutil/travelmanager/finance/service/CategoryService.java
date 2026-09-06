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

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final DefaultCategoryProvider defaultCategoryProvider;

    public CategoryService(CategoryRepository categoryRepository, DefaultCategoryProvider defaultCategoryProvider) {
        this.categoryRepository = categoryRepository;
        this.defaultCategoryProvider = defaultCategoryProvider;
    }

    /**
     * Seeds a starter set on first read so a new user isn't dropped into an empty picker with no
     * idea what to type. Idempotent — it only fires when the user has no categories at all, so a
     * user who deliberately deleted every category doesn't get them resurrected on next login
     * (soft-deleted rows still count as existing).
     */
    @Transactional
    public List<CategoryResponse> listCategories(Long userId) {
        if (!categoryRepository.existsByUserId(userId)) {
            categoryRepository.saveAll(defaultCategoryProvider.createFor(userId));
        }
        return categoryRepository.findByUserIdAndDeletedAtIsNullOrderByNameAsc(userId).stream()
                .map(CategoryResponse::from)
                .toList();
    }

    @Transactional
    public CategoryResponse createCategory(Long userId, CategoryRequest request) {
        Category category = new Category();
        category.setId(UUID.randomUUID());
        category.setUserId(userId);
        apply(category, request);
        return CategoryResponse.from(categoryRepository.save(category));
    }

    @Transactional
    public CategoryResponse updateCategory(Long userId, UUID categoryId, CategoryRequest request) {
        Category category = requireOwned(userId, categoryId);
        apply(category, request);
        return CategoryResponse.from(categoryRepository.save(category));
    }

    /**
     * Soft delete. Existing transactions keep pointing at the id and simply render as
     * uncategorised — rewriting history to "uncategorised" would quietly change past reports.
     */
    @Transactional
    public void deleteCategory(Long userId, UUID categoryId) {
        Category category = requireOwned(userId, categoryId);
        if (!category.isDeleted()) {
            category.setDeletedAt(Instant.now());
            categoryRepository.save(category);
        }
    }

    private Category requireOwned(Long userId, UUID categoryId) {
        return categoryRepository.findByIdAndUserId(categoryId, userId)
                .orElseThrow(() -> new CategoryNotFoundException("Không tìm thấy danh mục"));
    }

    private void apply(Category category, CategoryRequest request) {
        // An online edit is by definition the newest one this device knows about, so it must bump
        // clientUpdatedAt too — otherwise a stale edit queued offline could later out-rank it.
        category.setClientUpdatedAt(Instant.now());
        category.setName(request.name().trim());
        category.setKind(request.kind());
        category.setIcon(request.icon());
    }

    /** Exposed for TransactionService's validation without leaking the repository itself. */
    @Transactional(readOnly = true)
    public boolean isUsableCategory(Long userId, UUID categoryId, TransactionKind kind) {
        return categoryRepository.findByIdAndUserId(categoryId, userId)
                .filter(category -> !category.isDeleted())
                .filter(category -> category.getKind() == kind)
                .isPresent();
    }
}
