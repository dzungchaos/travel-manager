package com.selfutil.travelmanager.finance.dto.response;

import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * DTO layer: response shape for {@code GET /api/v1/finance/summary} — totals for a period plus a
 * per-category breakdown, which is what the statistics screen draws its summary cards and pie
 * chart from.
 *
 * <p>Amounts are summed per currency rather than converted: this service has no exchange-rate
 * source of its own, and silently mixing currencies would produce a confidently wrong number.
 * ({@code trip-service} converts because a shared trip needs one settlement figure; personal
 * tracking doesn't have that forcing function.)
 *
 * @param from      the period's inclusive lower bound as passed by the caller, or {@code null} if
 *                  none was given.
 * @param to        the period's inclusive upper bound as passed by the caller, or {@code null} if
 *                  none was given.
 * @param totals    one entry per currency actually used in the period.
 * @param byCategory one entry per distinct (category, kind, currency) combination actually used
 *                  in the period.
 */
public record SummaryResponse(
        Instant from,
        Instant to,
        List<CurrencyTotal> totals,
        List<CategoryBreakdown> byCategory) {

    /**
     * Income/expense/net totals for one currency.
     *
     * @param currency the currency this total is denominated in.
     * @param income   sum of every {@code INCOME} transaction in this currency for the period.
     * @param expense  sum of every {@code EXPENSE} transaction in this currency for the period.
     * @param net      {@code income - expense}; negative means the user spent more than they
     *                 earned in this currency over the period.
     */
    public record CurrencyTotal(
            String currency,
            BigDecimal income,
            BigDecimal expense,
            BigDecimal net) {
    }

    /**
     * One slice of the per-category pie/bar chart: the total (and share of that total) one
     * category contributed within one kind and currency.
     *
     * @param categoryId   the category's id, or {@code null} for entries the user never
     *                     categorised.
     * @param categoryName the category's display name at the time of the request — resolved even
     *                     for a since-deleted category so historical reports stay meaningful, or
     *                     the fixed label "Chưa phân loại" ("uncategorised") when {@code
     *                     categoryId} is {@code null}.
     * @param icon         the category's icon identifier, or {@code null} if uncategorised or the
     *                     category has none.
     * @param kind         income or expense — the kind of the transactions summed into this
     *                     slice (not necessarily the category's own {@code kind}, though under
     *                     normal validation they always match).
     * @param currency     the currency this slice's amount is denominated in.
     * @param total        sum of this (category, kind, currency) combination's transactions for
     *                     the period.
     * @param percentage   {@code total}'s share of every slice sharing the same {@code kind} and
     *                     {@code currency}, expressed 0–100 and rounded to 1 decimal place.
     */
    public record CategoryBreakdown(
            UUID categoryId,
            String categoryName,
            String icon,
            TransactionKind kind,
            String currency,
            BigDecimal total,
            BigDecimal percentage) {
    }
}
