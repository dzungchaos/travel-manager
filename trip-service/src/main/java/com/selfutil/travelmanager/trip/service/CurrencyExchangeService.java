package com.selfutil.travelmanager.trip.service;

import java.math.BigDecimal;

/**
 * Layer: service (abstraction). Converts an amount between currencies. The first
 * implementation ({@link StaticCurrencyExchangeService}) uses a static rate table
 * (trip-service/CLAUDE.md §6); this interface exists so it can later be swapped for a real
 * exchange-rate API without touching callers ({@code SettlementService},
 * {@code ExpenseExportService}) — an application of the dependency-inversion principle so
 * the settlement algorithm depends on this abstraction, not on how rates are actually sourced.
 */
public interface CurrencyExchangeService {

    /**
     * @param amount       the amount to convert, in {@code fromCurrency}
     * @param fromCurrency ISO 4217 code the amount is currently expressed in
     * @param toCurrency   ISO 4217 code to convert to
     * @return {@code amount} converted to {@code toCurrency}, rounded to 2 decimal places
     * @throws IllegalArgumentException if either currency has no configured rate (implementation-dependent)
     */
    BigDecimal convert(BigDecimal amount, String fromCurrency, String toCurrency);
}
