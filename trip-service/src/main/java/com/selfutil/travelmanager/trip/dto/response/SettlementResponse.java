package com.selfutil.travelmanager.trip.dto.response;

import java.util.List;

/**
 * Layer: dto/response. Returned by {@code GET /api/v1/trips/{tripId}/settlement} and
 * {@code POST /api/v1/trips/{tripId}/settlement/payments} — see {@code SettlementService}
 * for how {@code transactions} is computed.
 *
 * @param currency     the trip's default currency; every amount in {@code transactions} is
 *                     expressed in this currency
 * @param transactions the minimized list of settling transactions; empty if every member's
 *                     balance is already zero
 */
public record SettlementResponse(String currency, List<SettlementTransaction> transactions) {
}
