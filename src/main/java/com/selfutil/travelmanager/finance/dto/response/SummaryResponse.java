package com.selfutil.travelmanager.finance.dto.response;

import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Totals for a period plus a per-category breakdown — what the statistics screen draws its
 * summary cards and pie chart from.
 *
 * Amounts are summed per currency rather than converted: this service has no exchange-rate
 * source of its own, and silently mixing currencies would produce a confidently wrong number.
 * (trip-service converts because a shared trip needs one settlement figure; personal tracking
 * doesn't have that forcing function.)
 */
public record SummaryResponse(
        Instant from,
        Instant to,
        List<CurrencyTotal> totals,
        List<CategoryBreakdown> byCategory) {

    public record CurrencyTotal(
            String currency,
            BigDecimal income,
            BigDecimal expense,
            /** income - expense; negative means the user spent more than they earned. */
            BigDecimal net) {
    }

    public record CategoryBreakdown(
            /** Null for entries the user never categorised. */
            UUID categoryId,
            String categoryName,
            String icon,
            TransactionKind kind,
            String currency,
            BigDecimal total,
            /** Share of that kind's total for the same currency, 0–100, rounded to 1 decimal. */
            BigDecimal percentage) {
    }
}
