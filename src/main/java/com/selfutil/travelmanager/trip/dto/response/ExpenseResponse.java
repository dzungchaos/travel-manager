package com.selfutil.travelmanager.trip.dto.response;

import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Layer: dto/response. Returned by {@code POST /api/v1/trips/{tripId}/expenses} and
 * {@code GET /api/v1/trips/{tripId}/expenses}.
 *
 * @param id        expense id
 * @param tripId    the trip this expense belongs to
 * @param title     what the expense was for
 * @param amount    total expense amount, in {@code currency}
 * @param currency  ISO 4217 currency code the expense was paid in
 * @param category  the expense's category (user-chosen or auto-suggested)
 * @param paidBy    user id of whoever paid
 * @param spentAt   when the expense actually happened
 * @param placeId   id of the linked place, or {@code null} if none is attached
 * @param splits    each member's share of the total; sums exactly to {@code amount}
 * @param createdAt when this expense row was created
 */
public record ExpenseResponse(
        Long id,
        Long tripId,
        String title,
        BigDecimal amount,
        String currency,
        ExpenseCategory category,
        Long paidBy,
        Instant spentAt,
        Long placeId,
        List<ExpenseSplitResponse> splits,
        Instant createdAt) {
}
