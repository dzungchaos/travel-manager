package com.selfutil.travelmanager.finance;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point for finance-service — the personal finance tracking service of the travel-manager
 * system (categories, income/expense transactions, monthly statistics, and offline-first sync for
 * mobile-app). Runs standalone on port 8283, behind the Gateway. See this repo's {@code
 * README.md} for the full business scope and {@code docs/ARCHITECTURE.md} §16 for how it fits
 * into the wider system.
 *
 * <p>{@code @ConfigurationPropertiesScan} picks up {@link
 * com.selfutil.travelmanager.finance.config.JwtProperties} without needing an explicit {@code
 * @EnableConfigurationProperties} on it.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class FinanceServiceApplication {

    /**
     * Boots the Spring application context.
     *
     * @param args standard Java command-line arguments, forwarded to Spring Boot (e.g.
     *             {@code --spring.profiles.active=local}).
     */
    public static void main(String[] args) {
        SpringApplication.run(FinanceServiceApplication.class, args);
    }
}
