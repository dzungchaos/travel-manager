package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.config.CurrencyExchangeProperties;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
public class StaticCurrencyExchangeService implements CurrencyExchangeService {

    private final CurrencyExchangeProperties properties;

    public StaticCurrencyExchangeService(CurrencyExchangeProperties properties) {
        this.properties = properties;
    }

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

    private BigDecimal rateFor(String currency) {
        BigDecimal rate = properties.ratesToVnd().get(currency.toUpperCase());
        if (rate == null) {
            throw new IllegalArgumentException("Không có tỷ giá cấu hình cho đơn vị tiền tệ: " + currency);
        }
        return rate;
    }
}
