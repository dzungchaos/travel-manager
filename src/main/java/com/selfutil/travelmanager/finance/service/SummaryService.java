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
 * Service layer: aggregates a period of a user's transactions into the numbers the statistics
 * screen shows — called from {@code SummaryController} ({@code GET /api/v1/finance/summary}),
 * used by both the web-app statistics tab and (via the same endpoint) any client that wants
 * server-computed totals rather than recomputing them locally. The mobile-app's own statistics
 * screen deliberately does <b>not</b> call this: it must work fully offline, so it re-implements
 * the same grouping/percentage rules in JS against its local SQLite copy — see this repo's
 * {@code README.md} for why that duplication is an accepted trade-off rather than an oversight.
 *
 * <p>Aggregation happens in Java rather than SQL on purpose: the data set is one person's own
 * transactions for one period (hundreds of rows at most), and keeping it here means the grouping
 * rules — per currency, per kind, uncategorised handling — are readable in one place instead of
 * spread across a hand-tuned {@code GROUP BY} with a join.
 */
@Service
public class SummaryService {

    private static final String UNCATEGORISED_LABEL = "Chưa phân loại";
    private static final int PERCENTAGE_SCALE = 1;

    private final MoneyTransactionRepository transactionRepository;
    private final CategoryRepository categoryRepository;

    /**
     * @param transactionRepository source of the period's transactions.
     * @param categoryRepository    source of category names/icons for the breakdown — queried
     *                              unfiltered by {@code deletedAt} (see {@link #summarise}) so a
     *                              deleted category's name still resolves for historical entries.
     */
    public SummaryService(MoneyTransactionRepository transactionRepository, CategoryRepository categoryRepository) {
        this.transactionRepository = transactionRepository;
        this.categoryRepository = categoryRepository;
    }

    /**
     * Computes the totals and category breakdown for one user over one period.
     *
     * @param userId authenticated user id; every transaction and category read is scoped to this
     *               id.
     * @param from   inclusive lower bound on {@code occurredAt}, or {@code null} for "since the
     *               beginning".
     * @param to     inclusive upper bound on {@code occurredAt}, or {@code null} for "until now".
     * @return per-currency income/expense/net totals plus a per-category, per-kind, per-currency
     * breakdown with percentages — see {@link #totalsPerCurrency} and {@link #breakdown}.
     */
    @Transactional(readOnly = true)
    public SummaryResponse summarise(Long userId, Instant from, Instant to) {
        List<MoneyTransaction> transactions = transactionRepository.findAll(
                TransactionSpecifications.matching(userId, from, to, null, null));
        // Not filtered by deletedAt: a deleted category must still resolve its name/icon for
        // transactions recorded before it was deleted (see the comment on the breakdown() call
        // below), only the category itself disappears from pick lists elsewhere.
        Map<UUID, Category> categories = categoryRepository.findByUserId(userId).stream()
                .collect(Collectors.toMap(Category::getId, Function.identity()));

        return new SummaryResponse(from, to, totalsPerCurrency(transactions), breakdown(transactions, categories));
    }

    /**
     * Sums income, expense, and net (income − expense) separately for each currency present in
     * {@code transactions}. Currencies are never converted or combined into one figure — this
     * service has no exchange-rate source, and silently mixing currencies would produce a
     * confidently wrong number (unlike {@code trip-service}, which must convert because a shared
     * trip needs one settlement figure).
     *
     * @param transactions the period's transactions, already scoped to one user.
     * @return one {@link SummaryResponse.CurrencyTotal} per distinct currency, ordered by the
     * currency's first appearance in {@code transactions} so the user's dominant currency stays
     * first instead of jumping around between requests.
     */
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

    /**
     * Composite grouping key for one slice of the per-category breakdown: a category can appear
     * once per (kind, currency) pair it was actually used with. A typed record is used instead of
     * a hand-built string key (e.g. {@code kind + "|" + currency}) so two different combinations
     * can never collide on a coincidental separator match, and so the compiler enforces both
     * {@link Object#equals} and {@link Object#hashCode} consistently for map lookups.
     */
    private record KindCurrency(TransactionKind kind, String currency) {
    }

    /**
     * Groups {@code transactions} by category, kind, and currency, and turns each group into a
     * {@link SummaryResponse.CategoryBreakdown} slice with its share of that kind-and-currency's
     * total.
     *
     * @param transactions the period's transactions, already scoped to one user.
     * @param categories   this user's categories (including soft-deleted ones) keyed by id, used
     *                     to resolve each slice's display name and icon.
     * @return one breakdown slice per distinct (category, kind, currency) combination actually
     * used, sorted by kind, then currency, then descending total.
     */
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
        Map<KindCurrency, BigDecimal> kindCurrencyTotals = new LinkedHashMap<>();
        totals.forEach((bucket, amount) -> kindCurrencyTotals.merge(
                new KindCurrency(bucket.kind(), bucket.currency()), amount, BigDecimal::add));

        return totals.entrySet().stream()
                .map(entry -> {
                    Bucket bucket = entry.getKey();
                    BigDecimal amount = entry.getValue();
                    BigDecimal denominator = kindCurrencyTotals.get(new KindCurrency(bucket.kind(), bucket.currency()));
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

    /**
     * Sums {@code transactions} of one {@code kind}, grouped by a caller-supplied key (currently
     * always {@link MoneyTransaction#getCurrency()}).
     *
     * @param transactions the transactions to sum.
     * @param kind         only transactions of this kind are included.
     * @param keyFn        extracts the grouping key from each transaction.
     * @return sum of {@link MoneyTransaction#getAmount()} per key, insertion-ordered.
     */
    private static Map<String, BigDecimal> sumBy(List<MoneyTransaction> transactions,
                                                  TransactionKind kind,
                                                  Function<MoneyTransaction, String> keyFn) {
        return transactions.stream()
                .filter(t -> t.getKind() == kind)
                .collect(Collectors.groupingBy(keyFn,
                        LinkedHashMap::new,
                        Collectors.reducing(BigDecimal.ZERO, MoneyTransaction::getAmount, BigDecimal::add)));
    }

    /**
     * @param amount amount of one breakdown slice.
     * @param total  total of every slice sharing the same kind and currency; may be {@code null}
     *               or zero if nothing was tracked in that bucket.
     * @return {@code amount}'s share of {@code total} as a percentage, 0–100, rounded half-up to
     * {@link #PERCENTAGE_SCALE} decimal place(s); {@code 0} if {@code total} is {@code null} or
     * zero, to avoid dividing by zero.
     */
    private static BigDecimal percentage(BigDecimal amount, BigDecimal total) {
        if (total == null || total.signum() == 0) {
            return BigDecimal.ZERO.setScale(PERCENTAGE_SCALE, RoundingMode.HALF_UP);
        }
        return amount.multiply(BigDecimal.valueOf(100))
                .divide(total, PERCENTAGE_SCALE, RoundingMode.HALF_UP);
    }
}
