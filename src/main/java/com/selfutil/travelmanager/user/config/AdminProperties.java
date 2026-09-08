package com.selfutil.travelmanager.user.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds the {@code admin.*} configuration namespace (layer: config), i.e. the
 * {@code ADMIN_API_KEY} env var. Consumed exclusively by
 * {@link com.selfutil.travelmanager.user.security.AdminKeyAuthFilter} to authenticate requests
 * to {@code /api/v1/admin/**}.
 *
 * @param apiKey the shared secret the admin must send in the {@code X-Admin-Key} header; a
 *               single static value with no rotation mechanism (acceptable at this app's
 *               single-admin, &lt;50-user scale — see {@code AdminKeyAuthFilter}'s Javadoc for
 *               the compensating controls). Must never be hardcoded or logged.
 */
@ConfigurationProperties(prefix = "admin")
public record AdminProperties(String apiKey) {
}
