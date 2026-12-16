package com.selfutil.travelmanager.finance.service;

import com.selfutil.travelmanager.finance.dto.request.TransactionRequest;
import com.selfutil.travelmanager.finance.entity.MoneyTransaction;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import com.selfutil.travelmanager.finance.exception.InvalidTransactionException;
import com.selfutil.travelmanager.finance.exception.TransactionNotFoundException;
import com.selfutil.travelmanager.finance.repository.MoneyTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Characterization tests: they pin what the online CRUD path does today (web-app, and mobile-app
 * when online), so later changes to it show up as test failures. */
@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    private static final Long USER_ID = 42L;

    @Mock
    private MoneyTransactionRepository transactionRepository;
    @Mock
    private CategoryService categoryService;

    private TransactionService transactionService;

    @BeforeEach
    void setUp() {
        transactionService = new TransactionService(transactionRepository, categoryService);
    }

    @Test
    void create_belongsToCaller_upperCasesCurrency_andDefaultsDateToNow() {
        when(transactionRepository.save(any(MoneyTransaction.class))).thenAnswer(call -> call.getArgument(0));
        Instant before = Instant.now();

        transactionService.create(USER_ID, new TransactionRequest(TransactionKind.EXPENSE,
                new BigDecimal("50000"), "  vnd ", null, null, "Cà phê"));

        Instant after = Instant.now();
        ArgumentCaptor<MoneyTransaction> saved = ArgumentCaptor.forClass(MoneyTransaction.class);
        verify(transactionRepository).save(saved.capture());
        assertThat(saved.getValue().getId()).isNotNull();
        assertThat(saved.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getValue().getKind()).isEqualTo(TransactionKind.EXPENSE);
        assertThat(saved.getValue().getAmount()).isEqualByComparingTo("50000");
        assertThat(saved.getValue().getCurrency()).isEqualTo("VND");
        assertThat(saved.getValue().getCategoryId()).isNull();
        assertThat(saved.getValue().getOccurredAt()).isBetween(before, after);
        assertThat(saved.getValue().getClientUpdatedAt()).isBetween(before, after);
        assertThat(saved.getValue().getNote()).isEqualTo("Cà phê");
        assertThat(saved.getValue().isDeleted()).isFalse();
    }

    @Test
    void create_withUsableCategory_keepsIt() {
        UUID categoryId = UUID.randomUUID();
        when(categoryService.isUsableCategory(USER_ID, categoryId, TransactionKind.INCOME)).thenReturn(true);
        when(transactionRepository.save(any(MoneyTransaction.class))).thenAnswer(call -> call.getArgument(0));

        transactionService.create(USER_ID, new TransactionRequest(TransactionKind.INCOME,
                new BigDecimal("1000000"), "VND", categoryId, null, null));

        ArgumentCaptor<MoneyTransaction> saved = ArgumentCaptor.forClass(MoneyTransaction.class);
        verify(transactionRepository).save(saved.capture());
        assertThat(saved.getValue().getCategoryId()).isEqualTo(categoryId);
    }

    @Test
    void create_withCategoryNotUsableForItsKind_isRejected() {
        UUID incomeCategoryId = UUID.randomUUID();
        when(categoryService.isUsableCategory(USER_ID, incomeCategoryId, TransactionKind.EXPENSE)).thenReturn(false);
        TransactionRequest request = new TransactionRequest(TransactionKind.EXPENSE,
                new BigDecimal("50000"), "VND", incomeCategoryId, null, null);

        assertThatThrownBy(() -> transactionService.create(USER_ID, request))
                .isInstanceOf(InvalidTransactionException.class);
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void update_ownTransaction_replacesItsFields() {
        MoneyTransaction existing = liveTransaction();
        Instant occurredAt = Instant.parse("2026-12-01T03:00:00Z");
        when(transactionRepository.findByIdAndUserId(existing.getId(), USER_ID)).thenReturn(Optional.of(existing));
        when(transactionRepository.save(existing)).thenReturn(existing);

        transactionService.update(USER_ID, existing.getId(), new TransactionRequest(TransactionKind.INCOME,
                new BigDecimal("75000"), "usd", null, occurredAt, "Hoàn tiền"));

        verify(transactionRepository).save(existing);
        assertThat(existing.getUserId()).isEqualTo(USER_ID);
        assertThat(existing.getKind()).isEqualTo(TransactionKind.INCOME);
        assertThat(existing.getAmount()).isEqualByComparingTo("75000");
        assertThat(existing.getCurrency()).isEqualTo("USD");
        assertThat(existing.getOccurredAt()).isEqualTo(occurredAt);
        assertThat(existing.getNote()).isEqualTo("Hoàn tiền");
    }

    @Test
    void update_transactionNotOwnedByCaller_isNotFound() {
        UUID othersTransactionId = UUID.randomUUID();
        when(transactionRepository.findByIdAndUserId(othersTransactionId, USER_ID)).thenReturn(Optional.empty());
        TransactionRequest request = new TransactionRequest(TransactionKind.EXPENSE,
                new BigDecimal("50000"), "VND", null, null, null);

        assertThatThrownBy(() -> transactionService.update(USER_ID, othersTransactionId, request))
                .isInstanceOf(TransactionNotFoundException.class);
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void update_deletedTransaction_isNotFound() {
        MoneyTransaction deleted = liveTransaction();
        deleted.setDeletedAt(Instant.now());
        when(transactionRepository.findByIdAndUserId(deleted.getId(), USER_ID)).thenReturn(Optional.of(deleted));
        TransactionRequest request = new TransactionRequest(TransactionKind.EXPENSE,
                new BigDecimal("50000"), "VND", null, null, null);

        assertThatThrownBy(() -> transactionService.update(USER_ID, deleted.getId(), request))
                .isInstanceOf(TransactionNotFoundException.class);
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void delete_ownTransaction_isOnlyMarkedDeleted_soTheDeletionCanSync() {
        MoneyTransaction existing = liveTransaction();
        when(transactionRepository.findByIdAndUserId(existing.getId(), USER_ID)).thenReturn(Optional.of(existing));
        Instant before = Instant.now();

        transactionService.delete(USER_ID, existing.getId());

        verify(transactionRepository).save(existing);
        verify(transactionRepository, never()).delete(any(MoneyTransaction.class));
        verify(transactionRepository, never()).deleteById(any());
        assertThat(existing.getDeletedAt()).isBetween(before, Instant.now());
    }

    @Test
    void delete_transactionNotOwnedByCaller_isNotFound() {
        UUID othersTransactionId = UUID.randomUUID();
        when(transactionRepository.findByIdAndUserId(othersTransactionId, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transactionService.delete(USER_ID, othersTransactionId))
                .isInstanceOf(TransactionNotFoundException.class);
        verify(transactionRepository, never()).save(any());
    }

    /** The Javadoc on {@code delete} calls this a silent no-op, but the code answers 404. This pins
     * what the code does; which one is intended is a separate decision. */
    @Test
    void delete_alreadyDeletedTransaction_isNotFound() {
        MoneyTransaction deleted = liveTransaction();
        Instant deletedAt = Instant.parse("2026-12-01T03:00:00Z");
        deleted.setDeletedAt(deletedAt);
        when(transactionRepository.findByIdAndUserId(deleted.getId(), USER_ID)).thenReturn(Optional.of(deleted));

        assertThatThrownBy(() -> transactionService.delete(USER_ID, deleted.getId()))
                .isInstanceOf(TransactionNotFoundException.class);
        verify(transactionRepository, never()).save(any());
        assertThat(deleted.getDeletedAt()).isEqualTo(deletedAt);
    }

    private static MoneyTransaction liveTransaction() {
        MoneyTransaction transaction = new MoneyTransaction();
        transaction.setId(UUID.randomUUID());
        transaction.setUserId(USER_ID);
        transaction.setKind(TransactionKind.EXPENSE);
        transaction.setAmount(new BigDecimal("50000"));
        transaction.setCurrency("VND");
        transaction.setOccurredAt(Instant.parse("2026-11-30T03:00:00Z"));
        transaction.setClientUpdatedAt(Instant.parse("2026-11-30T03:00:00Z"));
        return transaction;
    }
}
