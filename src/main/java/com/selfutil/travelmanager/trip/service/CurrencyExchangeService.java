package com.selfutil.travelmanager.trip.service;

import java.math.BigDecimal;

/**
 * Converts an amount between currencies. The first implementation uses a static
 * rate table (trip-service/CLAUDE.md §6); this interface exists so it can later be
 * swapped for a real exchange-rate API without touching callers.
 */
public interface CurrencyExchangeService {

    BigDecimal convert(BigDecimal amount, String fromCurrency, String toCurrency);
}
