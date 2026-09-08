package com.selfutil.travelmanager.gateway.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RouteConfigTest {

    private final RouteConfig routeConfig =
            new RouteConfig("http://user-service", "http://trip-service", "http://finance-service");

    @Test
    void tripPaths_resolveToTripService() {
        assertThat(routeConfig.resolveTargetBaseUrl("/api/v1/trips")).isEqualTo("http://trip-service");
        assertThat(routeConfig.resolveTargetBaseUrl("/api/v1/trips/1/expenses")).isEqualTo("http://trip-service");
        assertThat(routeConfig.resolveTargetBaseUrl("/api/v1/trips/1/settlement")).isEqualTo("http://trip-service");
    }

    @Test
    void financePaths_resolveToFinanceService() {
        assertThat(routeConfig.resolveTargetBaseUrl("/api/v1/finance")).isEqualTo("http://finance-service");
        assertThat(routeConfig.resolveTargetBaseUrl("/api/v1/finance/sync")).isEqualTo("http://finance-service");
    }

    @Test
    void authPaths_resolveToUserService() {
        assertThat(routeConfig.resolveTargetBaseUrl("/api/v1/auth/login")).isEqualTo("http://user-service");
    }

    @Test
    void adminPaths_resolveToUserService() {
        assertThat(routeConfig.resolveTargetBaseUrl("/api/v1/admin/reset-password")).isEqualTo("http://user-service");
    }

    @Test
    void userAndFriendPaths_resolveToUserService() {
        assertThat(routeConfig.resolveTargetBaseUrl("/api/v1/users/me")).isEqualTo("http://user-service");
        assertThat(routeConfig.resolveTargetBaseUrl("/api/v1/friends")).isEqualTo("http://user-service");
    }

    @Test
    void unknownPath_resolvesToNull() {
        assertThat(routeConfig.resolveTargetBaseUrl("/actuator/health")).isNull();
        assertThat(routeConfig.resolveTargetBaseUrl("/api/v2/whatever")).isNull();
    }
}
