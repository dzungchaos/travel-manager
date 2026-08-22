package com.selfutil.travelmanager.trip.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * HTTP client for calling user-service directly (internal service-to-service call,
 * not through the Gateway — see docs/CLAUDE.md and trip-service/CLAUDE.md §1).
 * Uses the synchronous {@link RestClient} rather than reactive WebClient since
 * trip-service is a plain Spring MVC (servlet) app with no other reactive dependency.
 */
@Configuration
public class WebClientConfig {

    @Bean
    public RestClient userServiceRestClient(UserServiceProperties userServiceProperties) {
        return RestClient.builder()
                .baseUrl(userServiceProperties.baseUrl())
                .build();
    }
}
