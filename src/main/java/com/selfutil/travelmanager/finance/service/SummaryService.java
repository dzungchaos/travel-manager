package com.selfutil.travelmanager.finance.service;

import com.selfutil.travelmanager.finance.dto.response.SummaryResponse;
import com.selfutil.travelmanager.finance.entity.Category;
import com.selfutil.travelmanager.finance.entity.MoneyTransaction;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import com.selfutil.travelmanager.finance.repository.CategoryRepository;
import com.selfutil.travelmanager.finance.repository.MoneyTransactionRepository;
import com.selfutil.travelmanager.finance.repository.TransactionSpecifications;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Aggregates a period into the numbers the statistics screen shows.
 *
 * Aggregation happens in Java rather than SQL on purpose: the data set is one person's own
 * transactions for one period (hundreds of rows at most), and keeping it here means the grouping
 * rules — per currency, per kind, uncategorised handling — are readable in one place instead of
 * spread across a hand-tuned GROUP BY with a join.
 */
@Service
public class SummaryService {

    private static final String UNCATEGORISED_LABEL = "Chưa phân loại";
    private static final int PERCENTAGE_SCALE = 1;

    private final MoneyTransactionRepository transactionRepository;
    private final CategoryRepository categoryRepository;

    public SummaryService(MoneyTransactionRepository transactionRepository, CategoryRepository categoryRepository) {
        this.transactionRepository = transactionRepository;
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public SummaryResponse summarise(Long userId, Instant from, Instant to) {
        List<MoneyTransaction> transactions = transactionRepository.findAll(
                TransactionSpecifications.matching(userId, from, to, null, null));
        Map<UUID, Category> categories = categoryRepository.findByUserId(userId).stream()
                .collect(Collectors.toMap(Category::getId, Function.identity()));

        return new SummaryResponse(from, to, totalsPerCurrency(transactions), breakdown(transactions, categories));
    }

    private List<SummaryResponse.CurrencyTotal> totalsPerCurrency(List<MoneyTransaction> transactions) {
        Map<String, BigDecimal> income = sumBy(transactions, TransactionKind.INCOME, MoneyTransaction::getCurrency);
        Map<String, BigDecimal> expense = sumBy(transactions, TransactionKind.EXPENSE, MoneyTransaction::getCurrency);

        // LinkedHashSet-like ordering: currencies appear in the order they were first seen, so the
        // user's main currency (by far the most common) stays first instead of jumping around.
        List<String> currencies = new ArrayList<>(new LinkedHashMap<>(
                transactions.stream().collect(Collectors.toMap(
                        MoneyTransaction::getCurrency, t -> Boolean.TRUE, (a, b) -> a, LinkedHashMap::new)))
                .keySet());

        return currencies.stream().map(currency -> {
            BigDecimal in = income.getOrDefault(currency, BigDecimal.ZERO);
            BigDecimal out = expense.getOrDefault(currency, BigDecimal.ZERO);
            return new SummaryResponse.CurrencyTotal(currency, in, out, in.subtract(out));
        }).toList();
    }

    private List<SummaryResponse.CategoryBreakdown> breakdown(List<MoneyTransaction> transactions,
                                                               Map<UUID, Category> categories) {
        record Bucket(TransactionKind kind, String currency, UUID categoryId) {
        }

        Map<Bucket, BigDecimal> totals = new LinkedHashMap<>();
        for (MoneyTransaction transaction : transactions) {
            Bucket bucket = new Bucket(transaction.getKind(), transaction.getCurrency(), transaction.getCategoryId());
            totals.merge(bucket, transaction.getAmount(), BigDecimal::add);
        }

        // Denominator for the percentage: the total of the same kind *and* currency, so slices of
        // one pie chart always add up to 100 even when the user tracks several currencies.
        Map<String, BigDecimal> kindCurrencyTotals = new LinkedHashMap<>();
        totals.forEach((bucket, amount) ->
                kindCurrencyTotals.merge(bucket.kind() + "|" + bucket.currency(), amount, BigDecimal::add));

        return totals.entrySet().stream()
                .map(entry -> {
                    Bucket bucket = entry.getKey();
                    BigDecimal amount = entry.getValue();
                    BigDecimal denominator = kindCurrencyTotals.get(bucket.kind() + "|" + bucket.currency());
                    Category category = bucket.categoryId() == null ? null : categories.get(bucket.categoryId());

                    return new SummaryResponse.CategoryBreakdown(
                            bucket.categoryId(),
                            // A deleted category keeps its name here so historical reports stay
                            // meaningful; only a genuinely unknown id falls back to the label.
                            category != null ? category.getName() : UNCATEGORISED_LABEL,
                            category != null ? category.getIcon() : null,
                            bucket.kind(),
                            bucket.currency(),
                            amount,
                            percentage(amount, denominator));
                })
                .sorted(Comparator
                        .comparing(SummaryResponse.CategoryBreakdown::kind)
                        .thenComparing(SummaryResponse.CategoryBreakdown::currency)
                        .thenComparing(SummaryResponse.CategoryBreakdown::total, Comparator.reverseOrder()))
                .toList();
    }

    private static Map<String, BigDecimal> sumBy(List<MoneyTransaction> transactions,
                                                  TransactionKind kind,
                                                  Function<MoneyTransaction, String> keyFn) {
        return transactions.stream()
                .filter(t -> t.getKind() == kind)
                .collect(Collectors.groupingBy(keyFn,
                        LinkedHashMap::new,
                        Collectors.reducing(BigDecimal.ZERO, MoneyTransaction::getAmount, BigDecimal::add)));
    }

    private static BigDecimal percentage(BigDecimal amount, BigDecimal total) {
        if (total == null || total.signum() == 0) {
            return BigDecimal.ZERO.setScale(PERCENTAGE_SCALE, RoundingMode.HALF_UP);
        }
        return amount.multiply(BigDecimal.valueOf(100))
                .divide(total, PERCENTAGE_SCALE, RoundingMode.HALF_UP);
    }
}
