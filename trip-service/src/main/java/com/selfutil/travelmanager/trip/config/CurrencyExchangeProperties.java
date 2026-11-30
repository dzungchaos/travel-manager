package com.selfutil.travelmanager.trip.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Layer: config (dto). Binds the {@code currency-exchange.*} configuration prefix — the
 * static rate table {@link com.selfutil.travelmanager.trip.service.StaticCurrencyExchangeService}
 * uses. Configured in {@code application.yml} per environment rather than hardcoded, so
 * rates can be adjusted without a code change (trip-service/CLAUDE.md §6: "chưa cần gọi API
 * tỷ giá real-time" for the first version).
 *
 * @param ratesToVnd currency code (e.g. {@code USD}) to how many VND 1 unit of it is worth
 */
@ConfigurationProperties(prefix = "currency-exchange")
public record CurrencyExchangeProperties(Map<String, BigDecimal> ratesToVnd) {
}
