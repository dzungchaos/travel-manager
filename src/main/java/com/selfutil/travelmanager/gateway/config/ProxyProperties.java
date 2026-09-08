package com.selfutil.travelmanager.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Config layer: externalized timeout tuning for the single outbound {@code RestClient} bean
 * ({@link ProxyClientConfig#proxyRestClient}) that {@code ProxyForwardingFilter} uses to call
 * user-service/trip-service/finance-service.
 *
 * <p>These two values used to be hardcoded literals inside {@link ProxyClientConfig}. Externalized
 * to config to match every other cross-cutting setting in this gateway ({@link JwtProperties},
 * {@link CorsProperties}, {@link RouteConfig}) — none of them are baked into code — and because a
 * timeout is exactly the kind of value that legitimately differs per environment (a slower dev
 * machine, a Cloudflare Tunnel hop adding latency in {@code dev} vs. plain localhost calls in
 * {@code local}) without needing a rebuild.
 *
 * @param connectTimeoutMs max time to establish the TCP connection to a downstream service, in
 *                          milliseconds. Must be positive. Bound from {@code proxy.connect-timeout-ms}
 *                          (env {@code PROXY_CONNECT_TIMEOUT_MS}), default {@code 3000} (3s) in
 *                          {@code application.yml} — downstream services run on localhost/LAN, so a
 *                          slow *connect* almost always means the service is down, not just busy;
 *                          a short timeout lets {@code ProxyForwardingFilter} fail fast with a 502
 *                          instead of hanging the client's request.
 * @param readTimeoutMs     max time to wait for the downstream response after the request has been
 *                          sent, in milliseconds. Must be positive. Bound from
 *                          {@code proxy.read-timeout-ms} (env {@code PROXY_READ_TIMEOUT_MS}),
 *                          default {@code 10000} (10s) in {@code application.yml} — long enough to
 *                          cover the slowest known downstream call (trip-service's Excel export,
 *                          which builds the workbook synchronously before responding).
 */
@ConfigurationProperties(prefix = "proxy")
public record ProxyProperties(long connectTimeoutMs, long readTimeoutMs) {
}
