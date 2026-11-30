package com.selfutil.travelmanager.trip.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Layer: config. HTTP client for calling user-service directly (internal service-to-service
 * call, not through the Gateway — see docs/CLAUDE.md and trip-service/CLAUDE.md §1).
 * Uses the synchronous {@link RestClient} rather than reactive WebClient since
 * trip-service is a plain Spring MVC (servlet) app with no other reactive dependency.
 */
@Configuration
public class WebClientConfig {

    /**
     * @param userServiceProperties supplies {@code user-service.base-url} (e.g.
     *                               {@code http://localhost:8281}), read from the
     *                               {@code USER_SERVICE_BASE_URL} environment variable
     * @return a {@link RestClient} pre-configured with user-service's base URL, injected into
     *         {@code UserServiceClient}
     */
    @Bean
    public RestClient userServiceRestClient(UserServiceProperties userServiceProperties) {
        return RestClient.builder()
                .baseUrl(userServiceProperties.baseUrl())
                .build();
    }
}
