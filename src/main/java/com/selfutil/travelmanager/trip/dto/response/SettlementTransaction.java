package com.selfutil.travelmanager.trip.dto.response;

import java.math.BigDecimal;

public record SettlementTransaction(
        Long fromUserId,
        String fromDisplayName,
        Long toUserId,
        String toDisplayName,
        BigDecimal amount) {
}
