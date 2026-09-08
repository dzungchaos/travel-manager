package com.selfutil.travelmanager.trip.dto.response;

import java.math.BigDecimal;

/**
 * Layer: dto/response. One minimized settling transaction within
 * {@code SettlementResponse.transactions} — the API-facing mirror of
 * {@code SettlementService.NetTransfer}, with display names resolved from user-service.
 *
 * @param fromUserId      the debtor's user id
 * @param fromDisplayName the debtor's display name, from user-service; may be {@code null}
 *                        if the lookup failed to return a value
 * @param toUserId        the creditor's user id
 * @param toDisplayName   the creditor's display name, from user-service; may be {@code null}
 *                        if the lookup failed to return a value
 * @param amount          how much {@code fromUserId} must pay {@code toUserId}, in the
 *                        trip's default currency
 */
public record SettlementTransaction(
        Long fromUserId,
        String fromDisplayName,
        Long toUserId,
        String toDisplayName,
        BigDecimal amount) {
}
