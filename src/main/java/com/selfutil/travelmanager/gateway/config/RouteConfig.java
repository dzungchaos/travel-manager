package com.selfutil.travelmanager.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Route table: path prefix -> downstream service base URL (see gateway-service/CLAUDE.md §5).
 * {@code /api/v1/trips/**} covers members/expenses/places/settlement too since they all
 * nest under a trip path; {@code /api/v1/finance/**} covers personal income/expense tracking,
 * which is a separate bounded context from trips (docs/ARCHITECTURE.md §16). Everything else
 * under {@code /api/v1/**} defaults to user-service (covers /users, /friends, /auth, /admin).
 */
@ConfigurationProperties(prefix = "gateway")
public record RouteConfig(String userServiceBaseUrl, String tripServiceBaseUrl, String financeServiceBaseUrl) {

    public String resolveTargetBaseUrl(String path) {
        if (path.startsWith("/api/v1/trips")) {
            return tripServiceBaseUrl;
        }
        if (path.startsWith("/api/v1/finance")) {
            return financeServiceBaseUrl;
        }
        if (path.startsWith("/api/v1/")) {
            return userServiceBaseUrl;
        }
        return null;
    }
}
