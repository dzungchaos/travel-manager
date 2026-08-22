package com.selfutil.travelmanager.trip.dto.response;

import java.math.BigDecimal;

public record ExpenseSplitResponse(Long userId, BigDecimal amount) {
}
