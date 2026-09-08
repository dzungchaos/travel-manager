package com.selfutil.travelmanager.trip.dto.request;

/**
 * Confirms a payment received by the current user. {@code fromUserId} null means
 * "confirm every outstanding debt currently owed to me in this trip".
 */
public record ConfirmSettlementPaymentRequest(Long fromUserId) {
}
