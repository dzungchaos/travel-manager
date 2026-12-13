package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.config.CurrencyExchangeProperties;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Characterization tests: pin down how amounts are converted today, with application.yml's rates. */
class StaticCurrencyExchangeServiceTest {

    private final StaticCurrencyExchangeService service = new StaticCurrencyExchangeService(
            new CurrencyExchangeProperties(Map.of(
                    "VND", new BigDecimal("1"),
                    "USD", new BigDecimal("25000"),
                    "JPY", new BigDecimal("165"))));

    @Test
    void convert_sameCurrency_roundsHalfUpToTwoDecimalsWithoutLookingUpARate() {
        // "XYZ" has no configured rate: it is never looked up when both codes match.
        assertThat(service.convert(new BigDecimal("10.005"), "XYZ", "xyz")).isEqualTo(new BigDecimal("10.01"));
        assertThat(service.convert(new BigDecimal("10"), "VND", "VND")).isEqualTo(new BigDecimal("10.00"));
    }

    @Test
    void convert_toVnd_multipliesByTheRate() {
        assertThat(service.convert(new BigDecimal("12.34"), "USD", "VND")).isEqualTo(new BigDecimal("308500.00"));
    }

    @Test
    void convert_fromVnd_dividesByTheRateAndRoundsHalfUpToTwoDecimals() {
        // 125 / 25000 = 0.005: HALF_UP gives 0.01 (HALF_EVEN would give 0.00)
        assertThat(service.convert(new BigDecimal("125"), "VND", "USD")).isEqualTo(new BigDecimal("0.01"));
        assertThat(service.convert(new BigDecimal("100000.00"), "VND", "USD")).isEqualTo(new BigDecimal("4.00"));
    }

    @Test
    void convert_betweenTwoForeignCurrencies_goesThroughVnd() {
        // 1000 JPY * 165 = 165000 VND, / 25000 = 6.60 USD
        assertThat(service.convert(new BigDecimal("1000"), "JPY", "USD")).isEqualTo(new BigDecimal("6.60"));
        // 1000 USD * 25000 = 25000000 VND, / 165 = 151515.1515... JPY
        assertThat(service.convert(new BigDecimal("1000"), "USD", "JPY")).isEqualTo(new BigDecimal("151515.15"));
    }

    @Test
    void convert_currencyCodesIgnoreCase() {
        assertThat(service.convert(new BigDecimal("1"), "usd", "Vnd")).isEqualTo(new BigDecimal("25000.00"));
    }

    @Test
    void convert_unconfiguredCurrency_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> service.convert(BigDecimal.ONE, "GBP", "VND"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("GBP");
        assertThatThrownBy(() -> service.convert(BigDecimal.ONE, "VND", "GBP"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("GBP");
    }
}
