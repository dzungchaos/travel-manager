package com.selfutil.travelmanager.trip.dto.request;

/**
 * Layer: dto/request. Body of {@code POST /api/v1/trips/{tripId}/settlement/payments}
 * (confirm-payment flow — the "Đã nhận" / "Xác nhận đã nhận tất cả" buttons on
 * SettlementSummary in web-app, SettlementScreen in mobile-app). The request may be omitted
 * entirely (the controller accepts a {@code null} body), which is equivalent to
 * {@code fromUserId} being {@code null}. {@code toUserId} is deliberately not a field here —
 * the confirming user is always taken from the caller's own JWT, never from the request body,
 * so a caller can only ever confirm payments made to themselves.
 *
 * @param fromUserId the specific debtor whose payment to confirm, or {@code null} to confirm
 *                    every debt currently owed to the caller in this trip (bulk "confirm all")
 */
public record ConfirmSettlementPaymentRequest(Long fromUserId) {
}
