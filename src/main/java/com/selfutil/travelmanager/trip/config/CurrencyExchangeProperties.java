package com.selfutil.travelmanager.trip.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.Map;

/** Static rate table: how many VND is 1 unit of each currency worth. */
@ConfigurationProperties(prefix = "currency-exchange")
public record CurrencyExchangeProperties(Map<String, BigDecimal> ratesToVnd) {
}
