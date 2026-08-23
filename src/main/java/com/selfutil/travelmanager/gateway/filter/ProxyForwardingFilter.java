package com.selfutil.travelmanager.gateway.filter;

import com.selfutil.travelmanager.gateway.config.RouteConfig;
import com.selfutil.travelmanager.gateway.exception.GlobalExceptionHandler;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.util.Collections;
import java.util.Set;

/**
 * The actual reverse proxy: after {@link JwtAuthGlobalFilter} lets a request through,
 * forwards it verbatim (method, headers, body) to whichever downstream service
 * {@link RouteConfig} resolves for the path, then streams the response back unchanged.
 * This is the "equivalent" of spring-cloud-starter-gateway's routing — see README for why.
 */
@Component
@Order(2)
public class ProxyForwardingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ProxyForwardingFilter.class);

    // Hop-by-hop / connection-specific headers that must not be blindly copied between
    // the client<->gateway and gateway<->downstream legs. x-forwarded-for is excluded here
    // (not just skipped) because we recompute and set it ourselves below — a client could
    // otherwise send its own X-Forwarded-For and spoof its way past downstream rate limiting.
    private static final Set<String> SKIP_REQUEST_HEADERS =
            Set.of("host", "content-length", "connection", "transfer-encoding", "x-forwarded-for");
    private static final Set<String> SKIP_RESPONSE_HEADERS = Set.of("content-length", "connection", "transfer-encoding");

    private final RouteConfig routeConfig;
    private final RestClient proxyRestClient;
    private final GlobalExceptionHandler errorWriter;

    public ProxyForwardingFilter(RouteConfig routeConfig, RestClient proxyRestClient, GlobalExceptionHandler errorWriter) {
        this.routeConfig = routeConfig;
        this.proxyRestClient = proxyRestClient;
        this.errorWriter = errorWriter;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        // Anything outside /api/v1/** (e.g. this gateway's own /actuator/health) is handled
        // locally by Spring Boot, not proxied — let it fall through to the normal dispatch.
        return !request.getRequestURI().startsWith("/api/v1/");
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        String targetBaseUrl = routeConfig.resolveTargetBaseUrl(path);
        if (targetBaseUrl == null) {
            errorWriter.writeError(response, HttpStatus.NOT_FOUND, "Không tìm thấy route cho " + path);
            return;
        }

        String queryString = request.getQueryString();
        URI targetUri = URI.create(targetBaseUrl + path + (queryString != null ? "?" + queryString : ""));
        byte[] requestBody = request.getInputStream().readAllBytes();

        try {
            RestClient.RequestBodySpec requestSpec = proxyRestClient
                    .method(HttpMethod.valueOf(request.getMethod()))
                    .uri(targetUri);
            copyRequestHeaders(request, requestSpec);
            requestSpec.header("X-Forwarded-For", resolveClientIp(request));

            // Only attach a body (and let RestClient negotiate a Content-Type for it) when the
            // client actually sent one — RequestBodySpec.body(byte[]) sets Content-Type:
            // application/octet-stream even for an empty array, which downstream Spring
            // controllers using @RequestBody(required = false) then reject outright (e.g. the
            // cookie-only POST /auth/refresh, which has no body at all).
            RestClient.RequestHeadersSpec<?> finalRequestSpec =
                    requestBody.length > 0 ? requestSpec.body(requestBody) : requestSpec;

            var downstreamResponse = finalRequestSpec
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (req, res) -> {
                        // no-op: we forward every status code as-is, we never want retrieve() to throw here
                    })
                    .toEntity(byte[].class);

            response.setStatus(downstreamResponse.getStatusCode().value());
            copyResponseHeaders(downstreamResponse.getHeaders(), response);
            byte[] responseBody = downstreamResponse.getBody();
            if (responseBody != null) {
                response.getOutputStream().write(responseBody);
            }

            log.info("{} {} -> {} ({})", request.getMethod(), path, targetBaseUrl,
                    downstreamResponse.getStatusCode().value());
        } catch (ResourceAccessException e) {
            log.warn("{} {} -> 502 (downstream {} unreachable: {})", request.getMethod(), path, targetBaseUrl, e.getMessage());
            errorWriter.writeError(response, HttpStatus.BAD_GATEWAY, "Không thể kết nối tới service đích");
        }
    }

    /**
     * Best-effort real client IP, forwarded downstream so services like user-service can
     * rate-limit per-client instead of seeing every request as coming from this Gateway's own
     * loopback connection. Priority: {@code Cf-Connecting-Ip} (set by Cloudflare's edge when
     * traffic comes through the Cloudflare Tunnel — trustworthy, not client-settable) →
     * first hop of an existing {@code X-Forwarded-For} (e.g. a local reverse proxy in dev) →
     * the TCP-level remote address (direct connections, e.g. mobile app over LAN).
     */
    String resolveClientIp(HttpServletRequest request) {
        String cfConnectingIp = request.getHeader("Cf-Connecting-Ip");
        if (cfConnectingIp != null && !cfConnectingIp.isBlank()) {
            return cfConnectingIp.trim();
        }
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private void copyRequestHeaders(HttpServletRequest request, RestClient.RequestBodySpec requestSpec) {
        Collections.list(request.getHeaderNames()).forEach(name -> {
            if (!SKIP_REQUEST_HEADERS.contains(name.toLowerCase())) {
                Collections.list(request.getHeaders(name)).forEach(value -> requestSpec.header(name, value));
            }
        });
    }

    private void copyResponseHeaders(HttpHeaders headers, HttpServletResponse response) {
        headers.forEach((name, values) -> {
            if (!SKIP_RESPONSE_HEADERS.contains(name.toLowerCase())) {
                values.forEach(value -> response.addHeader(name, value));
            }
        });
    }
}
