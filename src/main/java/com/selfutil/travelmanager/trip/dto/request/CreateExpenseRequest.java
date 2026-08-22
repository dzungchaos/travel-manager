package com.selfutil.travelmanager.trip.dto.request;

import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * {@code category}, {@code spentAt}, {@code splits}, {@code participantUserIds}, {@code placeId}
 * and {@code newPlace} are all optional — see trip-service/CLAUDE.md §5 for the fallback rules.
 * At most one of {@code placeId} / {@code newPlace} should be set.
 */
public record CreateExpenseRequest(
        @NotBlank @Size(max = 200) String title,
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        @NotBlank @Pattern(regexp = "^[A-Za-z]{3}$") String currency,
        ExpenseCategory category,
        @NotNull Long paidBy,
        List<Long> participantUserIds,
        @Valid List<ExpenseSplitRequest> splits,
        Instant spentAt,
        Long placeId,
        @Valid CreatePlaceRequest newPlace) {
}
