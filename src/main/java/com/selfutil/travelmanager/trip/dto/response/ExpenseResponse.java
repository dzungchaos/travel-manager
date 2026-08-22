package com.selfutil.travelmanager.trip.dto.response;

import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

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
