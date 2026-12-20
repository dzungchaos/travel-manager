package com.selfutil.travelmanager.finance.service;

import com.selfutil.travelmanager.finance.dto.request.CategoryRequest;
import com.selfutil.travelmanager.finance.entity.Category;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import com.selfutil.travelmanager.finance.exception.CategoryNotFoundException;
import com.selfutil.travelmanager.finance.repository.CategoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Characterization tests: they pin what category CRUD, default seeding and the "is this category
 * usable for this transaction" check do today, so later changes to them show up as test failures. */
@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    private static final Long USER_ID = 42L;

    @Mock
    private CategoryRepository categoryRepository;
    @Captor
    private ArgumentCaptor<List<Category>> seeded;

    private CategoryService categoryService;

    @BeforeEach
    void setUp() {
        categoryService = new CategoryService(categoryRepository, new DefaultCategoryProvider());
    }

    @Test
    void listCategories_userWithNoCategories_seedsTheDefaultsBeforeListing() {
        Category active = category(TransactionKind.EXPENSE);
        when(categoryRepository.existsByUserId(USER_ID)).thenReturn(false);
        when(categoryRepository.findByUserIdAndDeletedAtIsNullOrderByNameAsc(USER_ID)).thenReturn(List.of(active));

        var listed = categoryService.listCategories(USER_ID);

        InOrder order = inOrder(categoryRepository);
        order.verify(categoryRepository).saveAll(seeded.capture());
        order.verify(categoryRepository).findByUserIdAndDeletedAtIsNullOrderByNameAsc(USER_ID);
        assertThat(seeded.getValue()).hasSize(10)
                .allSatisfy(category -> {
                    assertThat(category.getId()).isNotNull();
                    assertThat(category.getUserId()).isEqualTo(USER_ID);
                });
        assertThat(seeded.getValue()).filteredOn(category -> category.getKind() == TransactionKind.EXPENSE).hasSize(7);
        assertThat(seeded.getValue()).filteredOn(category -> category.getKind() == TransactionKind.INCOME).hasSize(3);
        assertThat(listed).singleElement().satisfies(response -> assertThat(response.id()).isEqualTo(active.getId()));
    }

    /** {@code existsByUserId} counts deleted rows too, so a user who deleted every category
     * doesn't get the defaults back. */
    @Test
    void listCategories_userWhoAlreadyHasCategories_isNotSeededAgain() {
        when(categoryRepository.existsByUserId(USER_ID)).thenReturn(true);
        when(categoryRepository.findByUserIdAndDeletedAtIsNullOrderByNameAsc(USER_ID)).thenReturn(List.of());

        assertThat(categoryService.listCategories(USER_ID)).isEmpty();

        verify(categoryRepository, never()).saveAll(anyList());
    }

    @Test
    void createCategory_belongsToCaller_withTrimmedName() {
        when(categoryRepository.save(any(Category.class))).thenAnswer(call -> call.getArgument(0));
        Instant before = Instant.now();

        categoryService.createCategory(USER_ID, new CategoryRequest("  Cà phê  ", TransactionKind.EXPENSE, "coffee"));

        ArgumentCaptor<Category> saved = ArgumentCaptor.forClass(Category.class);
        verify(categoryRepository).save(saved.capture());
        assertThat(saved.getValue().getId()).isNotNull();
        assertThat(saved.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getValue().getName()).isEqualTo("Cà phê");
        assertThat(saved.getValue().getKind()).isEqualTo(TransactionKind.EXPENSE);
        assertThat(saved.getValue().getIcon()).isEqualTo("coffee");
        assertThat(saved.getValue().getClientUpdatedAt()).isBetween(before, Instant.now());
        assertThat(saved.getValue().isDeleted()).isFalse();
    }

    @Test
    void updateCategory_ownCategory_replacesItsFields() {
        Category existing = category(TransactionKind.EXPENSE);
        when(categoryRepository.findByIdAndUserId(existing.getId(), USER_ID)).thenReturn(Optional.of(existing));
        when(categoryRepository.save(existing)).thenReturn(existing);
        Instant before = Instant.now();

        categoryService.updateCategory(USER_ID, existing.getId(), new CategoryRequest(" Lương ", TransactionKind.INCOME, null));

        verify(categoryRepository).save(existing);
        assertThat(existing.getUserId()).isEqualTo(USER_ID);
        assertThat(existing.getName()).isEqualTo("Lương");
        assertThat(existing.getKind()).isEqualTo(TransactionKind.INCOME);
        assertThat(existing.getIcon()).isNull();
        assertThat(existing.getClientUpdatedAt()).isBetween(before, Instant.now());
    }

    @Test
    void updateCategory_notOwnedByCaller_isNotFound() {
        UUID othersCategoryId = UUID.randomUUID();
        when(categoryRepository.findByIdAndUserId(othersCategoryId, USER_ID)).thenReturn(Optional.empty());
        CategoryRequest request = new CategoryRequest("Cà phê", TransactionKind.EXPENSE, null);

        assertThatThrownBy(() -> categoryService.updateCategory(USER_ID, othersCategoryId, request))
                .isInstanceOf(CategoryNotFoundException.class);
        verify(categoryRepository, never()).save(any());
    }

    /** Unlike transactions, a deleted category can still be edited, and stays deleted. */
    @Test
    void updateCategory_deletedCategory_isStillUpdated_andStaysDeleted() {
        Category deleted = category(TransactionKind.EXPENSE);
        Instant deletedAt = Instant.parse("2026-12-01T03:00:00Z");
        deleted.setDeletedAt(deletedAt);
        when(categoryRepository.findByIdAndUserId(deleted.getId(), USER_ID)).thenReturn(Optional.of(deleted));
        when(categoryRepository.save(deleted)).thenReturn(deleted);

        categoryService.updateCategory(USER_ID, deleted.getId(), new CategoryRequest("Tên mới", TransactionKind.EXPENSE, null));

        verify(categoryRepository).save(deleted);
        assertThat(deleted.getName()).isEqualTo("Tên mới");
        assertThat(deleted.getDeletedAt()).isEqualTo(deletedAt);
    }

    @Test
    void deleteCategory_ownCategory_isOnlyMarkedDeleted_soTheDeletionCanSync() {
        Category existing = category(TransactionKind.EXPENSE);
        when(categoryRepository.findByIdAndUserId(existing.getId(), USER_ID)).thenReturn(Optional.of(existing));
        Instant before = Instant.now();

        categoryService.deleteCategory(USER_ID, existing.getId());

        verify(categoryRepository).save(existing);
        verify(categoryRepository, never()).delete(any(Category.class));
        verify(categoryRepository, never()).deleteById(any());
        assertThat(existing.getDeletedAt()).isBetween(before, Instant.now());
    }

    @Test
    void deleteCategory_alreadyDeletedCategory_isSilentlyIgnored() {
        Category deleted = category(TransactionKind.EXPENSE);
        Instant deletedAt = Instant.parse("2026-12-01T03:00:00Z");
        deleted.setDeletedAt(deletedAt);
        when(categoryRepository.findByIdAndUserId(deleted.getId(), USER_ID)).thenReturn(Optional.of(deleted));

        categoryService.deleteCategory(USER_ID, deleted.getId());

        verify(categoryRepository, never()).save(any());
        assertThat(deleted.getDeletedAt()).isEqualTo(deletedAt);
    }

    @Test
    void deleteCategory_notOwnedByCaller_isNotFound() {
        UUID othersCategoryId = UUID.randomUUID();
        when(categoryRepository.findByIdAndUserId(othersCategoryId, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> categoryService.deleteCategory(USER_ID, othersCategoryId))
                .isInstanceOf(CategoryNotFoundException.class);
        verify(categoryRepository, never()).save(any());
    }

    @Test
    void isUsableCategory_ownLiveCategoryOfTheSameKind_isUsable() {
        Category expense = category(TransactionKind.EXPENSE);
        when(categoryRepository.findByIdAndUserId(expense.getId(), USER_ID)).thenReturn(Optional.of(expense));

        assertThat(categoryService.isUsableCategory(USER_ID, expense.getId(), TransactionKind.EXPENSE)).isTrue();
    }

    @Test
    void isUsableCategory_categoryOfTheOtherKind_isNotUsable() {
        Category expense = category(TransactionKind.EXPENSE);
        when(categoryRepository.findByIdAndUserId(expense.getId(), USER_ID)).thenReturn(Optional.of(expense));

        assertThat(categoryService.isUsableCategory(USER_ID, expense.getId(), TransactionKind.INCOME)).isFalse();
    }

    @Test
    void isUsableCategory_deletedCategory_isNotUsable() {
        Category deleted = category(TransactionKind.EXPENSE);
        deleted.setDeletedAt(Instant.parse("2026-12-01T03:00:00Z"));
        when(categoryRepository.findByIdAndUserId(deleted.getId(), USER_ID)).thenReturn(Optional.of(deleted));

        assertThat(categoryService.isUsableCategory(USER_ID, deleted.getId(), TransactionKind.EXPENSE)).isFalse();
    }

    @Test
    void isUsableCategory_categoryNotOwnedByCaller_isNotUsable() {
        UUID othersCategoryId = UUID.randomUUID();
        when(categoryRepository.findByIdAndUserId(othersCategoryId, USER_ID)).thenReturn(Optional.empty());

        assertThat(categoryService.isUsableCategory(USER_ID, othersCategoryId, TransactionKind.EXPENSE)).isFalse();
    }

    private static Category category(TransactionKind kind) {
        Category category = new Category();
        category.setId(UUID.randomUUID());
        category.setUserId(USER_ID);
        category.setName("Ăn uống");
        category.setKind(kind);
        category.setClientUpdatedAt(Instant.parse("2026-11-30T03:00:00Z"));
        return category;
    }
}
