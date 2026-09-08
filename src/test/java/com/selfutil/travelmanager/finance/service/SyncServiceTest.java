package com.selfutil.travelmanager.finance.service;

import com.selfutil.travelmanager.finance.dto.request.SyncRequest;
import com.selfutil.travelmanager.finance.dto.response.SyncResponse;
import com.selfutil.travelmanager.finance.entity.Category;
import com.selfutil.travelmanager.finance.entity.MoneyTransaction;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import com.selfutil.travelmanager.finance.repository.CategoryRepository;
import com.selfutil.travelmanager.finance.repository.MoneyTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The merge rules are the part of this service most likely to silently corrupt a user's data,
 * so they're covered directly rather than only through the endpoint. */
@ExtendWith(MockitoExtension.class)
class SyncServiceTest {

    private static final Long USER_ID = 42L;

    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private MoneyTransactionRepository transactionRepository;
    @Mock
    private CategoryService categoryService;

    private SyncService syncService;

    @BeforeEach
    void setUp() {
        syncService = new SyncService(categoryRepository, transactionRepository, categoryService);
    }

    @Test
    void sync_newRowFromClient_isInserted() {
        UUID id = UUID.randomUUID();
        Instant editedAt = Instant.now();
        when(categoryRepository.findByIdAndUserId(id, USER_ID)).thenReturn(Optional.empty());
        stubEmptyPull();

        syncService.sync(USER_ID, new SyncRequest(null,
                List.of(new SyncRequest.CategoryChange(id, "Cà phê", TransactionKind.EXPENSE, "coffee", editedAt, null)),
                List.of()));

        ArgumentCaptor<Category> saved = ArgumentCaptor.forClass(Category.class);
        verify(categoryRepository).save(saved.capture());
        assertThat(saved.getValue().getId()).isEqualTo(id);
        assertThat(saved.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getValue().getName()).isEqualTo("Cà phê");
        assertThat(saved.getValue().getClientUpdatedAt()).isEqualTo(editedAt);
    }

    @Test
    void sync_clientEditOlderThanServer_isRejected() {
        UUID id = UUID.randomUUID();
        Instant serverEditedAt = Instant.now();
        Instant staleClientEdit = serverEditedAt.minus(5, ChronoUnit.MINUTES);

        Category existing = new Category();
        existing.setId(id);
        existing.setUserId(USER_ID);
        existing.setName("Tên trên server");
        existing.setClientUpdatedAt(serverEditedAt);
        when(categoryRepository.findByIdAndUserId(id, USER_ID)).thenReturn(Optional.of(existing));
        stubEmptyPull();

        syncService.sync(USER_ID, new SyncRequest(null,
                List.of(new SyncRequest.CategoryChange(id, "Tên cũ hơn", TransactionKind.EXPENSE, null,
                        staleClientEdit, null)),
                List.of()));

        verify(categoryRepository, never()).save(any());
        assertThat(existing.getName()).isEqualTo("Tên trên server");
    }

    @Test
    void sync_clientEditNewerThanServer_overwrites() {
        UUID id = UUID.randomUUID();
        Instant serverEditedAt = Instant.now().minus(5, ChronoUnit.MINUTES);
        Instant newerClientEdit = Instant.now();

        Category existing = new Category();
        existing.setId(id);
        existing.setUserId(USER_ID);
        existing.setName("Tên cũ");
        existing.setClientUpdatedAt(serverEditedAt);
        when(categoryRepository.findByIdAndUserId(id, USER_ID)).thenReturn(Optional.of(existing));
        stubEmptyPull();

        syncService.sync(USER_ID, new SyncRequest(null,
                List.of(new SyncRequest.CategoryChange(id, "Tên mới", TransactionKind.EXPENSE, null,
                        newerClientEdit, null)),
                List.of()));

        verify(categoryRepository).save(existing);
        assertThat(existing.getName()).isEqualTo("Tên mới");
        assertThat(existing.getClientUpdatedAt()).isEqualTo(newerClientEdit);
    }

    @Test
    void sync_offlineDeletion_isReplayedAsSoftDelete() {
        UUID id = UUID.randomUUID();
        Instant deletedAt = Instant.now();

        MoneyTransaction existing = new MoneyTransaction();
        existing.setId(id);
        existing.setUserId(USER_ID);
        existing.setClientUpdatedAt(deletedAt.minus(1, ChronoUnit.HOURS));
        when(transactionRepository.findByIdAndUserId(id, USER_ID)).thenReturn(Optional.of(existing));
        stubEmptyPull();

        syncService.sync(USER_ID, new SyncRequest(null, List.of(),
                List.of(new SyncRequest.TransactionChange(id, TransactionKind.EXPENSE, new BigDecimal("50000"),
                        "VND", null, deletedAt, null, deletedAt, deletedAt))));

        verify(transactionRepository).save(existing);
        assertThat(existing.isDeleted()).isTrue();
        assertThat(existing.getDeletedAt()).isEqualTo(deletedAt);
    }

    @Test
    void sync_pushedTransactionWithKindMismatchedCategory_isDowngradedToUncategorised() {
        // Backend must re-check "category kind matches transaction kind" for pushed sync changes
        // too, not just for the online CRUD path (TransactionService#apply) — otherwise a stale
        // or misbehaving client could bypass the very validation docs/ARCHITECTURE.md §16.2
        // documents as enforced "ngay từ backend" and silently corrupt reports.
        UUID id = UUID.randomUUID();
        UUID incomeCategoryId = UUID.randomUUID();
        Instant editedAt = Instant.now();
        when(transactionRepository.findByIdAndUserId(id, USER_ID)).thenReturn(Optional.empty());
        when(categoryService.isUsableCategory(USER_ID, incomeCategoryId, TransactionKind.EXPENSE))
                .thenReturn(false);
        stubEmptyPull();

        syncService.sync(USER_ID, new SyncRequest(null, List.of(),
                List.of(new SyncRequest.TransactionChange(id, TransactionKind.EXPENSE, new BigDecimal("50000"),
                        "VND", incomeCategoryId, editedAt, null, editedAt, null))));

        ArgumentCaptor<MoneyTransaction> saved = ArgumentCaptor.forClass(MoneyTransaction.class);
        verify(transactionRepository).save(saved.capture());
        assertThat(saved.getValue().getCategoryId()).isNull();
    }

    @Test
    void sync_pullReturnsEverythingChangedSinceWatermark() {
        Instant lastSyncedAt = Instant.now().minus(1, ChronoUnit.HOURS);
        Category changed = new Category();
        changed.setId(UUID.randomUUID());
        changed.setUserId(USER_ID);
        changed.setName("Đổi trên máy khác");
        when(categoryRepository.findByUserIdAndUpdatedAtGreaterThan(eq(USER_ID), eq(lastSyncedAt)))
                .thenReturn(List.of(changed));
        when(transactionRepository.findByUserIdAndUpdatedAtGreaterThan(eq(USER_ID), eq(lastSyncedAt)))
                .thenReturn(List.of());

        SyncResponse response = syncService.sync(USER_ID, new SyncRequest(lastSyncedAt, List.of(), List.of()));

        assertThat(response.categories()).hasSize(1);
        assertThat(response.categories().getFirst().name()).isEqualTo("Đổi trên máy khác");
        assertThat(response.syncedAt()).isNotNull();
    }

    @Test
    void sync_oversizedBatch_isRejected() {
        List<SyncRequest.CategoryChange> tooMany = java.util.stream.IntStream
                .rangeClosed(0, SyncService.MAX_CHANGES_PER_REQUEST)
                .mapToObj(i -> new SyncRequest.CategoryChange(UUID.randomUUID(), "c" + i,
                        TransactionKind.EXPENSE, null, Instant.now(), null))
                .toList();

        assertThatThrownBy(() -> syncService.sync(USER_ID, new SyncRequest(null, tooMany, List.of())))
                .isInstanceOf(IllegalArgumentException.class);

        verify(categoryRepository, never()).save(any());
    }

    private void stubEmptyPull() {
        when(categoryRepository.findByUserIdAndUpdatedAtGreaterThan(anyLong(), any())).thenReturn(List.of());
        when(transactionRepository.findByUserIdAndUpdatedAtGreaterThan(anyLong(), any())).thenReturn(List.of());
    }

    @Test
    void sync_alwaysEnsuresDefaultCategoriesSeededBeforePulling() {
        stubEmptyPull();

        syncService.sync(USER_ID, new SyncRequest(null, List.of(), List.of()));

        // A mobile-only user (never calls GET /categories, the only other place this used to run)
        // must still get their starter categories seeded — regression test for the 2026-09-08 fix.
        verify(categoryService).ensureDefaultCategoriesSeeded(USER_ID);
    }
}
