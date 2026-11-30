package com.selfutil.travelmanager.trip;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Layer: entry point. Spring Boot bootstrap class for trip-service — trips, trip members,
 * expenses (with splits, currency conversion, category auto-suggestion), settlement/debt
 * simplification, settlement-payment confirmation, places, trip notes, and Excel export
 * (see this repo's own {@code README.md} and {@code CLAUDE.md} for the full feature set).
 * {@link ConfigurationPropertiesScan} auto-discovers every {@code @ConfigurationProperties}
 * record under this package (see the {@code config} package) without needing each one
 * explicitly registered.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class TripServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(TripServiceApplication.class, args);
    }
}
