package com.selfutil.travelmanager.trip.dto.response;

import java.math.BigDecimal;

/**
 * Layer: dto/response. One member's share within {@code ExpenseResponse.splits}.
 *
 * @param userId the trip member this share belongs to
 * @param amount this member's share of the expense total, in the expense's own currency
 *               (not converted)
 */
public record ExpenseSplitResponse(Long userId, BigDecimal amount) {
}
