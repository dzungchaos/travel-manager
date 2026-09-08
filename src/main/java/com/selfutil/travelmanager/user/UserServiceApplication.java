package com.selfutil.travelmanager.user;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point for the User Service — the sole owner of the {@code user_service} PostgreSQL
 * schema ({@code User}, {@code Friendship}) and of the RSA private key used to sign JWTs (see
 * {@code security.JwtTokenProvider}). Responsibilities: registration/login, JWT
 * issuing/refresh/revocation, the Telegram-notified forgot-password flow, profile management,
 * and friends — see the repo's own {@code CLAUDE.md} and {@code README.md} for the full
 * business-flow breakdown.
 *
 * <p>{@code @ConfigurationPropertiesScan} picks up the {@code @ConfigurationProperties} records
 * in {@code config} (e.g. {@link com.selfutil.travelmanager.user.config.JwtProperties}) without
 * needing each one separately registered as a {@code @Bean}.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class UserServiceApplication {

    /**
     * Standard Spring Boot bootstrap — delegates to {@link SpringApplication#run}.
     *
     * @param args command-line arguments, forwarded to Spring Boot (e.g.
     *             {@code --spring.profiles.active=local})
     */
    public static void main(String[] args) {
        SpringApplication.run(UserServiceApplication.class, args);
    }
}
