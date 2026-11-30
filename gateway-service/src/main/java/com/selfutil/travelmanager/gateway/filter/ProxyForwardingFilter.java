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
 * Filter layer: the actual reverse proxy. Registered as Servlet filter order {@code 2} — after
 * {@code CorsConfig}'s {@code CorsFilter} (order 0) and {@link JwtAuthGlobalFilter} (order 1) —
 * so only requests that are public or already authenticated ever reach here. Forwards a request
 * verbatim (method, headers, body, including any {@code Cookie} header, e.g. the refresh-token
 * cookie — see README "Refresh-token cookie flow") to whichever downstream service
 * {@link RouteConfig} resolves for the path, then streams the response back unchanged (including
 * any {@code Set-Cookie} header). This is the hand-rolled equivalent of
 * spring-cloud-starter-gateway's routing — see README for why this repo does not depend on it.
 *
 * <p>Stateless and holds no per-request instance state (all fields are injected singleton
 * collaborators), so this component is safe to reuse across concurrent requests without locking.
 */
@Component
@Order(2)
public class ProxyForwardingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ProxyForwardingFilter.class);

    // Hop-by-hop / connection-specific headers that must not be blindly copied between
    // the client<->gateway and gateway<->downstream legs. x-forwarded-for is excluded here
    // (not just skipped) because we recompute and set it ourselves below — a client could
    // otherwise send its own X-Forwarded-For and spoof its way past downstream rate limiting.
    /** Request headers never copied from the client leg to the downstream leg; see {@link #copyRequestHeaders}. */
    private static final Set<String> SKIP_REQUEST_HEADERS =
            Set.of("host", "content-length", "connection", "transfer-encoding", "x-forwarded-for");
    /** Response headers never copied from the downstream leg back to the client leg; see {@link #copyResponseHeaders}. */
    private static final Set<String> SKIP_RESPONSE_HEADERS = Set.of("content-length", "connection", "transfer-encoding");

    private final RouteConfig routeConfig;
    private final RestClient proxyRestClient;
    private final GlobalExceptionHandler errorWriter;

    /**
     * @param routeConfig     resolves a request path to the downstream service base URL to
     *                        forward it to
     * @param proxyRestClient the shared outbound HTTP client used to make the downstream call
     *                        (see {@code ProxyClientConfig})
     * @param errorWriter     writes the uniform JSON error body for 404 (no matching route) and
     *                        502 (downstream unreachable) responses
     */
    public ProxyForwardingFilter(RouteConfig routeConfig, RestClient proxyRestClient, GlobalExceptionHandler errorWriter) {
        this.routeConfig = routeConfig;
        this.proxyRestClient = proxyRestClient;
        this.errorWriter = errorWriter;
    }

    /**
     * Restricts this filter to only the gateway's proxied business API. Checked by
     * {@link OncePerRequestFilter} before every request reaches {@link #doFilterInternal}.
     *
     * <p>Anything outside {@code /api/v1/**} (e.g. this gateway's own {@code /actuator/health})
     * is handled locally by Spring Boot, not proxied — letting it fall through to the normal
     * dispatch instead of being intercepted here. (This filter originally ran on every request
     * unconditionally, which made {@code /actuator/health} get treated as "no route found" — a
     * real bug caught during manual end-to-end verification, not by any unit test; see README's
     * bug log.)
     *
     * @param request the incoming HTTP request
     * @return {@code true} (skip this filter) when the path does not start with {@code /api/v1/};
     *         {@code false} (run this filter) otherwise
     */
    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        // Anything outside /api/v1/** (e.g. this gateway's own /actuator/health) is handled
        // locally by Spring Boot, not proxied — let it fall through to the normal dispatch.
        return !request.getRequestURI().startsWith("/api/v1/");
    }

    /**
     * Forwards one request to its resolved downstream service and streams the response back.
     * Called by the Servlet container for every {@code /api/v1/**} request that already passed
     * {@link JwtAuthGlobalFilter} (public routes included).
     *
     * <p>Algorithm:
     * <ol>
     *   <li>Resolve the target base URL via {@link RouteConfig#resolveTargetBaseUrl}; if
     *       {@code null} (path outside any known bounded context), respond 404 and stop.</li>
     *   <li>Build the downstream {@link URI} by concatenating the target base URL with the
     *       original path and query string unchanged.</li>
     *   <li>Read the entire client request body into memory ({@code byte[]}) — acceptable at this
     *       app's scale (family/friends, &lt;50 users, no large uploads through the gateway; see
     *       {@code docs/CLAUDE.md} §1/§8), simpler than streaming, and the only way to know
     *       up-front whether a body exists at all (needed for the empty-body handling below).</li>
     *   <li>Copy every client header except {@link #SKIP_REQUEST_HEADERS} onto the outbound
     *       request, then overwrite {@code X-Forwarded-For} with {@link #resolveClientIp} so a
     *       client cannot spoof it.</li>
     *   <li>Attach the body only if non-empty — {@code RequestBodySpec.body(byte[])} always sets
     *       {@code Content-Type: application/octet-stream}, even for a zero-length array, which
     *       would make a legitimately bodyless request (e.g. the cookie-only
     *       {@code POST /auth/refresh}) get rejected downstream by
     *       {@code @RequestBody(required = false)} handlers expecting no {@code Content-Type} at
     *       all.</li>
     *   <li>Execute the call via {@code retrieve()} with a no-op {@code onStatus} handler so
     *       {@code RestClient} never throws on a 4xx/5xx downstream response — every status code
     *       is forwarded to the client as-is, since the gateway must not reinterpret a downstream
     *       service's business-level error responses.</li>
     *   <li>Copy the downstream status, headers (except {@link #SKIP_RESPONSE_HEADERS}, so
     *       {@code Set-Cookie} — e.g. the refresh-token cookie — passes through) and body straight
     *       onto the client response.</li>
     * </ol>
     * If the downstream call itself fails at the transport level (connection refused, timeout —
     * see {@code ProxyProperties}), the response is 502 instead of whatever partial state was
     * reached.
     *
     * @param request     the incoming HTTP request to forward
     * @param response    the outgoing HTTP response, populated either with the proxied downstream
     *                    response or with a gateway-generated 404/502 error body
     * @param filterChain unused beyond the {@link OncePerRequestFilter} contract — this filter is
     *                    terminal for every request it handles (it always either writes an error
     *                    or the full downstream response itself, never calls
     *                    {@code filterChain.doFilter})
     * @throws ServletException per {@link jakarta.servlet.Filter#doFilter} contract; not expected
     *                          to be thrown by this implementation
     * @throws IOException      if reading the client request body or writing the response fails
     */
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
     * loopback connection. Called once per request from {@link #doFilterInternal}.
     *
     * <p>Algorithm — priority order, first non-blank match wins:
     * <ol>
     *   <li>{@code Cf-Connecting-Ip} — set by Cloudflare's edge when traffic comes through the
     *       Cloudflare Tunnel; trustworthy because it is not client-settable (Cloudflare
     *       overwrites it, it never passes a client-supplied value through).</li>
     *   <li>First hop of an existing {@code X-Forwarded-For} — e.g. a local reverse proxy in
     *       dev.</li>
     *   <li>The TCP-level remote address — direct connections, e.g. the mobile app over LAN.</li>
     * </ol>
     * Package-private (not {@code private}) specifically so {@code ProxyForwardingFilterTest} can
     * exercise this algorithm directly without mocking the surrounding {@code RestClient} call.
     *
     * @param request the incoming HTTP request
     * @return the resolved client IP as a string, per the priority order above; never
     *         {@code null} (falls back to {@link HttpServletRequest#getRemoteAddr()}, which the
     *         Servlet container always populates)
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

    /**
     * Copies every client-request header onto the outbound downstream request, except
     * {@link #SKIP_REQUEST_HEADERS}. Preserves multi-valued headers (a header name can appear
     * more than once) and, notably, copies {@code Cookie} unchanged — this is how the
     * refresh-token cookie reaches user-service on {@code /auth/refresh} (see README
     * "Refresh-token cookie flow"). {@code X-Forwarded-For} is skipped here, not copied, because
     * {@link #doFilterInternal} sets its own trustworthy value via {@link #resolveClientIp}
     * immediately after calling this method.
     *
     * @param request     the incoming client request to copy headers from
     * @param requestSpec the in-progress outbound request builder to copy headers onto
     */
    private void copyRequestHeaders(HttpServletRequest request, RestClient.RequestBodySpec requestSpec) {
        Collections.list(request.getHeaderNames()).forEach(name -> {
            if (!SKIP_REQUEST_HEADERS.contains(name.toLowerCase())) {
                Collections.list(request.getHeaders(name)).forEach(value -> requestSpec.header(name, value));
            }
        });
    }

    /**
     * Copies every downstream-response header onto the outgoing client response, except
     * {@link #SKIP_RESPONSE_HEADERS}. Preserves multi-valued headers and, notably, copies
     * {@code Set-Cookie} unchanged — this is how user-service's {@code HttpOnly} refresh-token
     * cookie reaches the browser through the gateway (see README "Refresh-token cookie flow").
     *
     * @param headers  the downstream service's response headers
     * @param response the client-facing response to copy headers onto
     */
    private void copyResponseHeaders(HttpHeaders headers, HttpServletResponse response) {
        headers.forEach((name, values) -> {
            if (!SKIP_RESPONSE_HEADERS.contains(name.toLowerCase())) {
                values.forEach(value -> response.addHeader(name, value));
            }
        });
    }
}
