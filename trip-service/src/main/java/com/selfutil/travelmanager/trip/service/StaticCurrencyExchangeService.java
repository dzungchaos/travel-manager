package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.config.CurrencyExchangeProperties;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Layer: service. {@link CurrencyExchangeService} backed by a static, config-driven rate
 * table ({@link CurrencyExchangeProperties}, "how many VND is 1 unit of each currency
 * worth") rather than a live exchange-rate API — see the interface's Javadoc for why this is
 * swappable later.
 */
@Service
public class StaticCurrencyExchangeService implements CurrencyExchangeService {

    private final CurrencyExchangeProperties properties;

    public StaticCurrencyExchangeService(CurrencyExchangeProperties properties) {
        this.properties = properties;
    }

    /**
     * Converts via VND as a common intermediate currency: {@code amount * rate(from) / rate(to)}.
     * Same-currency conversions skip the rate lookup entirely (just rescales to 2 decimals),
     * so callers never need a configured rate for a trip's own default currency against itself.
     *
     * @throws IllegalArgumentException if {@code fromCurrency} or {@code toCurrency} has no
     *         entry in the configured {@code currency-exchange.rates-to-vnd} rate table
     */
    @Override
    public BigDecimal convert(BigDecimal amount, String fromCurrency, String toCurrency) {
        if (fromCurrency.equalsIgnoreCase(toCurrency)) {
            return amount.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal fromRate = rateFor(fromCurrency);
        BigDecimal toRate = rateFor(toCurrency);
        BigDecimal amountInVnd = amount.multiply(fromRate);
        return amountInVnd.divide(toRate, 2, RoundingMode.HALF_UP);
    }

    /** Looks up the configured VND rate for a currency code, case-insensitively. */
    private BigDecimal rateFor(String currency) {
        BigDecimal rate = properties.ratesToVnd().get(currency.toUpperCase());
        if (rate == null) {
            throw new IllegalArgumentException("Không có tỷ giá cấu hình cho đơn vị tiền tệ: " + currency);
        }
        return rate;
    }
}
