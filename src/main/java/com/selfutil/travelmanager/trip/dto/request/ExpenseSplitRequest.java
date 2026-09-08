package com.selfutil.travelmanager.trip.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * Layer: dto/request. One entry of {@code CreateExpenseRequest.splits} — a custom
 * (non-equal) share of an expense assigned to a specific member. When any splits are
 * supplied, their {@code amount}s must sum exactly to the expense's total amount, or
 * {@code ExpenseService} rejects the request with {@code InvalidExpenseSplitException}.
 *
 * @param userId the trip member this share belongs to; required, must be a current trip member
 * @param amount this member's share of the expense; required, must be at least {@code 0.01}
 */
public record ExpenseSplitRequest(
        @NotNull Long userId,
        @NotNull @DecimalMin(value = "0.01") BigDecimal amount) {
}
