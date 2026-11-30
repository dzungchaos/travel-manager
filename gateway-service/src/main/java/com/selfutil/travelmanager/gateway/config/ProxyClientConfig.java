package com.selfutil.travelmanager.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * Config layer: builds the single {@link RestClient} bean that {@code ProxyForwardingFilter} uses
 * to forward every proxied request to whichever downstream service {@link RouteConfig} resolves
 * (user-service, trip-service or finance-service).
 *
 * <p>This bean is a Spring singleton created once at application startup and reused for every
 * request for the lifetime of the app — not recreated per-request — so its underlying
 * {@link HttpClient} connection pool needs no explicit {@code @PreDestroy} cleanup: it is a daemon
 * thread pool reclaimed by the JVM on shutdown, the same as any other long-lived Spring-managed
 * client bean.
 */
@Configuration
public class ProxyClientConfig {

    /**
     * Builds the shared proxy {@link RestClient}, called once by Spring during context startup.
     *
     * <p>Uses {@link JdkClientHttpRequestFactory} ({@code java.net.http.HttpClient}) rather than
     * the legacy {@code SimpleClientHttpRequestFactory} ({@code HttpURLConnection}):
     * {@code HttpURLConnection} defaults {@code Content-Type} to
     * {@code application/x-www-form-urlencoded} for any POST/PUT with {@code doOutput} set, even
     * when zero bytes are written. That made every bodyless proxied request (e.g. the cookie-only
     * {@code POST /auth/refresh}, see README "Refresh-token cookie flow") reach the downstream
     * service with a bogus {@code Content-Type} and get rejected by its
     * {@code @RequestBody(required = false)} handler. {@code JdkClientHttpRequestFactory} has no
     * such implicit behavior.
     *
     * @param proxyProperties externalized connect/read timeouts (see {@link ProxyProperties} for
     *                        why these are config instead of literals)
     * @return a {@link RestClient} configured with the connect/read timeouts from
     *         {@code proxyProperties}
     */
    @Bean
    public RestClient proxyRestClient(ProxyProperties proxyProperties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(proxyProperties.connectTimeoutMs()))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(proxyProperties.readTimeoutMs()));
        return RestClient.builder().requestFactory(requestFactory).build();
    }
}
