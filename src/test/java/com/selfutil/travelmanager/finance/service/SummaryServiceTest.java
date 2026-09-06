package com.selfutil.travelmanager.finance.service;

import com.selfutil.travelmanager.finance.dto.response.SummaryResponse;
import com.selfutil.travelmanager.finance.entity.Category;
import com.selfutil.travelmanager.finance.entity.MoneyTransaction;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import com.selfutil.travelmanager.finance.repository.CategoryRepository;
import com.selfutil.travelmanager.finance.repository.MoneyTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SummaryServiceTest {

    private static final Long USER_ID = 7L;

    @Mock
    private MoneyTransactionRepository transactionRepository;
    @Mock
    private CategoryRepository categoryRepository;

    private SummaryService summaryService;

    @BeforeEach
    void setUp() {
        summaryService = new SummaryService(transactionRepository, categoryRepository);
    }

    @Test
    void summarise_computesIncomeExpenseAndNetPerCurrency() {
        when(transactionRepository.findAll(ArgumentMatchers.<org.springframework.data.jpa.domain.Specification<com.selfutil.travelmanager.finance.entity.MoneyTransaction>>any())).thenReturn(List.of(
                transaction(TransactionKind.INCOME, "20000000", "VND", null),
                transaction(TransactionKind.EXPENSE, "5000000", "VND", null),
                transaction(TransactionKind.EXPENSE, "120", "USD", null)));
        when(categoryRepository.findByUserId(USER_ID)).thenReturn(List.of());

        SummaryResponse summary = summaryService.summarise(USER_ID, null, null);

        SummaryResponse.CurrencyTotal vnd = summary.totals().stream()
                .filter(t -> t.currency().equals("VND")).findFirst().orElseThrow();
        assertThat(vnd.income()).isEqualByComparingTo("20000000");
        assertThat(vnd.expense()).isEqualByComparingTo("5000000");
        assertThat(vnd.net()).isEqualByComparingTo("15000000");

        SummaryResponse.CurrencyTotal usd = summary.totals().stream()
                .filter(t -> t.currency().equals("USD")).findFirst().orElseThrow();
        // Currencies are never merged — 120 USD must not be added to the VND figures.
        assertThat(usd.income()).isEqualByComparingTo("0");
        assertThat(usd.net()).isEqualByComparingTo("-120");
    }

    @Test
    void summarise_percentagesAreRelativeToSameKindAndCurrency() {
        UUID food = UUID.randomUUID();
        UUID transport = UUID.randomUUID();
        when(transactionRepository.findAll(ArgumentMatchers.<org.springframework.data.jpa.domain.Specification<com.selfutil.travelmanager.finance.entity.MoneyTransaction>>any())).thenReturn(List.of(
                transaction(TransactionKind.EXPENSE, "750000", "VND", food),
                transaction(TransactionKind.EXPENSE, "250000", "VND", transport),
                // Income must not dilute the expense percentages.
                transaction(TransactionKind.INCOME, "9000000", "VND", null)));
        when(categoryRepository.findByUserId(USER_ID)).thenReturn(List.of(
                category(food, "Ăn uống", TransactionKind.EXPENSE),
                category(transport, "Đi lại", TransactionKind.EXPENSE)));

        SummaryResponse summary = summaryService.summarise(USER_ID, null, null);

        SummaryResponse.CategoryBreakdown foodSlice = summary.byCategory().stream()
                .filter(b -> food.equals(b.categoryId())).findFirst().orElseThrow();
        SummaryResponse.CategoryBreakdown transportSlice = summary.byCategory().stream()
                .filter(b -> transport.equals(b.categoryId())).findFirst().orElseThrow();

        assertThat(foodSlice.percentage()).isEqualByComparingTo("75.0");
        assertThat(transportSlice.percentage()).isEqualByComparingTo("25.0");
    }

    @Test
    void summarise_transactionWithoutCategory_isLabelledUncategorised() {
        when(transactionRepository.findAll(ArgumentMatchers.<org.springframework.data.jpa.domain.Specification<com.selfutil.travelmanager.finance.entity.MoneyTransaction>>any())).thenReturn(List.of(
                transaction(TransactionKind.EXPENSE, "100000", "VND", null)));
        when(categoryRepository.findByUserId(USER_ID)).thenReturn(List.of());

        SummaryResponse summary = summaryService.summarise(USER_ID, null, null);

        assertThat(summary.byCategory()).hasSize(1);
        assertThat(summary.byCategory().getFirst().categoryId()).isNull();
        assertThat(summary.byCategory().getFirst().categoryName()).isEqualTo("Chưa phân loại");
    }

    @Test
    void summarise_noTransactions_returnsEmptyTotalsRatherThanFailing() {
        when(transactionRepository.findAll(ArgumentMatchers.<org.springframework.data.jpa.domain.Specification<com.selfutil.travelmanager.finance.entity.MoneyTransaction>>any())).thenReturn(List.of());
        when(categoryRepository.findByUserId(USER_ID)).thenReturn(List.of());

        SummaryResponse summary = summaryService.summarise(USER_ID, null, null);

        assertThat(summary.totals()).isEmpty();
        assertThat(summary.byCategory()).isEmpty();
    }

    private static MoneyTransaction transaction(TransactionKind kind, String amount, String currency, UUID categoryId) {
        MoneyTransaction transaction = new MoneyTransaction();
        transaction.setId(UUID.randomUUID());
        transaction.setUserId(USER_ID);
        transaction.setKind(kind);
        transaction.setAmount(new BigDecimal(amount));
        transaction.setCurrency(currency);
        transaction.setCategoryId(categoryId);
        transaction.setOccurredAt(Instant.now());
        return transaction;
    }

    private static Category category(UUID id, String name, TransactionKind kind) {
        Category category = new Category();
        category.setId(id);
        category.setUserId(USER_ID);
        category.setName(name);
        category.setKind(kind);
        return category;
    }
}
