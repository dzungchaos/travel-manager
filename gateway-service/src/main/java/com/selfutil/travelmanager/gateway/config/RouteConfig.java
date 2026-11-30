package com.selfutil.travelmanager.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Config layer: route table mapping a request path prefix to the downstream service base URL it
 * should be forwarded to (see gateway-service/CLAUDE.md §5). Consumed by
 * {@code ProxyForwardingFilter}, which calls {@link #resolveTargetBaseUrl} once per request.
 *
 * <p>{@code /api/v1/trips/**} covers members/expenses/places/notes/settlement too since they all
 * nest under a trip path (e.g. {@code /api/v1/trips/1/expenses}); {@code /api/v1/finance/**}
 * covers personal income/expense tracking, which is a separate bounded context from trips
 * (docs/ARCHITECTURE.md §16). Everything else under {@code /api/v1/**} defaults to user-service
 * (covers {@code /users}, {@code /friends}, {@code /auth}, {@code /admin}).
 *
 * @param userServiceBaseUrl    base URL of user-service (e.g. {@code http://localhost:8281}).
 *                              Bound from {@code gateway.user-service-base-url} (env
 *                              {@code USER_SERVICE_BASE_URL}), default {@code http://localhost:8281}.
 * @param tripServiceBaseUrl    base URL of trip-service. Bound from
 *                              {@code gateway.trip-service-base-url} (env
 *                              {@code TRIP_SERVICE_BASE_URL}), default {@code http://localhost:8282}.
 * @param financeServiceBaseUrl base URL of finance-service. Bound from
 *                              {@code gateway.finance-service-base-url} (env
 *                              {@code FINANCE_SERVICE_BASE_URL}), default
 *                              {@code http://localhost:8283}.
 */
@ConfigurationProperties(prefix = "gateway")
public record RouteConfig(String userServiceBaseUrl, String tripServiceBaseUrl, String financeServiceBaseUrl) {

    /**
     * Resolves which downstream service a given request path should be forwarded to. Called by
     * {@code ProxyForwardingFilter} for every request that reaches it (i.e. every path starting
     * with {@code /api/v1/}, see {@code ProxyForwardingFilter#shouldNotFilter}).
     *
     * <p>Algorithm: longest-context-first prefix match — checks the most specific bounded-context
     * prefixes ({@code /api/v1/trips}, {@code /api/v1/finance}) before falling back to the
     * catch-all {@code /api/v1/} prefix for user-service. This means new user-service routes
     * (e.g. a future {@code /api/v1/notifications}) need no change here, while a new bounded
     * context needs one new {@code if} plus a new base-URL field/env var.
     *
     * @param path the request URI path (e.g. {@code request.getRequestURI()}), expected to start
     *             with {@code /api/v1/} — callers outside that prefix should not invoke this (see
     *             {@code ProxyForwardingFilter#shouldNotFilter})
     * @return the resolved downstream base URL ({@link #tripServiceBaseUrl},
     *         {@link #financeServiceBaseUrl} or {@link #userServiceBaseUrl}), or {@code null} if
     *         {@code path} doesn't start with {@code /api/v1/} at all — the caller treats a
     *         {@code null} result as "no route", responding 404
     */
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
