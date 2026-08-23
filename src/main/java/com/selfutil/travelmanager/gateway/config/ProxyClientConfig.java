package com.selfutil.travelmanager.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class ProxyClientConfig {

    @Bean
    public RestClient proxyRestClient() {
        // JdkClientHttpRequestFactory (java.net.http.HttpClient), not the legacy
        // SimpleClientHttpRequestFactory (HttpURLConnection) — HttpURLConnection defaults
        // Content-Type to application/x-www-form-urlencoded for any POST/PUT with doOutput
        // set, even with zero bytes written, which made every bodyless proxied request (e.g.
        // the cookie-only POST /auth/refresh) reach downstream services with a bogus
        // Content-Type and get rejected by @RequestBody(required = false).
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder().requestFactory(requestFactory).build();
    }
}
