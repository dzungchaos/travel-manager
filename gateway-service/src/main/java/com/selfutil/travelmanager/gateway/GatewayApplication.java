package com.selfutil.travelmanager.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point of gateway-service — the single HTTP front door for every client (web-app,
 * mobile-app) of the travel-manager system. Clients never call user-service, trip-service or
 * finance-service directly; everything comes through this process first (see
 * {@code gateway-service/README.md} for the full request lifecycle).
 *
 * <p>This class only bootstraps the Spring context. All actual behavior — routing, JWT
 * gatekeeping, CORS, error shaping — lives in the {@code config}, {@code filter}, {@code security}
 * and {@code exception} packages; this gateway holds no business logic of its own
 * ({@code docs/CLAUDE.md} §4.1, {@code gateway-service/CLAUDE.md} §1).
 *
 * <p>{@link ConfigurationPropertiesScan} auto-registers every {@code @ConfigurationProperties}
 * record in this codebase ({@code JwtProperties}, {@code CorsProperties}, {@code RouteConfig},
 * {@code ProxyProperties}) as a bean without needing an explicit {@code @Bean} method for each.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class GatewayApplication {

    /**
     * Boots the Spring Boot application context. Invoked by the JVM when the packaged jar is run
     * (e.g. {@code mvn spring-boot:run} or {@code java -jar gateway-service.jar}), or by Maven's
     * spring-boot plugin during local development.
     *
     * @param args standard JVM command-line arguments, passed through to
     *             {@link SpringApplication#run(Class, String...)} (not used by this app directly;
     *             configuration comes from {@code application.yml}/environment variables instead)
     */
    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
