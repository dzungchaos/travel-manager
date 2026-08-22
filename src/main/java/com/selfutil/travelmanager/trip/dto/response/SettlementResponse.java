package com.selfutil.travelmanager.trip.dto.response;

import java.util.List;

public record SettlementResponse(String currency, List<SettlementTransaction> transactions) {
}
