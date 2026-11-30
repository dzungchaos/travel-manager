package com.selfutil.travelmanager.gateway.filter;

import com.selfutil.travelmanager.gateway.exception.GlobalExceptionHandler;
import com.selfutil.travelmanager.gateway.security.JwtValidator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Filter layer: the JWT gatekeeper. Registered as Servlet filter order {@code 1} — after
 * {@code CorsConfig}'s {@code CorsFilter} (order 0, so preflight {@code OPTIONS} is never
 * rejected here) and before {@link ProxyForwardingFilter} (order 2) — so an unauthenticated call
 * to a protected route is rejected with 401 before it ever reaches a downstream service
 * (gateway-service/CLAUDE.md §1).
 *
 * <p>Stateless and holds no per-request instance state (all fields are injected singleton
 * collaborators), so this component is safe to reuse across concurrent requests without locking.
 */
@Component
@Order(1)
public class JwtAuthGlobalFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthGlobalFilter.class);
    /** Standard HTTP header carrying the client's access token. */
    private static final String AUTH_HEADER = "Authorization";
    /** Required prefix of {@link #AUTH_HEADER}'s value before the raw token — RFC 6750. */
    private static final String BEARER_PREFIX = "Bearer ";

    private final PublicRouteMatcher publicRouteMatcher;
    private final JwtValidator jwtValidator;
    private final GlobalExceptionHandler errorWriter;

    /**
     * @param publicRouteMatcher decides which routes may skip the JWT check entirely
     * @param jwtValidator       verifies a token's signature and expiry
     * @param errorWriter        writes the uniform JSON 401 body when a request is rejected
     */
    public JwtAuthGlobalFilter(PublicRouteMatcher publicRouteMatcher, JwtValidator jwtValidator,
                                GlobalExceptionHandler errorWriter) {
        this.publicRouteMatcher = publicRouteMatcher;
        this.jwtValidator = jwtValidator;
        this.errorWriter = errorWriter;
    }

    /**
     * Runs once per incoming request (guaranteed by {@link OncePerRequestFilter} even across
     * internal forwards/includes). Called by the Servlet container for every request that reaches
     * this gateway, before Spring MVC dispatch.
     *
     * <p>Algorithm:
     * <ol>
     *   <li>If {@link PublicRouteMatcher#isPublic} says the path needs no auth (e.g.
     *       {@code /api/v1/auth/login}, {@code /api/v1/admin/**}), let the request through
     *       unchanged.</li>
     *   <li>Otherwise require an {@code Authorization: Bearer <token>} header — missing or
     *       malformed (no {@code "Bearer "} prefix) short-circuits with 401.</li>
     *   <li>Verify the extracted token via {@link JwtValidator#isValid} — signature/expiry
     *       failure short-circuits with 401.</li>
     *   <li>Otherwise the request is authenticated: pass it on to the next filter
     *       ({@link ProxyForwardingFilter}), which will forward it downstream. Note this filter
     *       does not attach any resolved identity to the request — it only gatekeeps; the
     *       downstream service independently decodes the same JWT from the (unmodified) forwarded
     *       {@code Authorization} header if it needs the caller's identity.</li>
     * </ol>
     *
     * @param request     the incoming HTTP request
     * @param response    the outgoing HTTP response — written directly (401 + JSON body) when
     *                    this filter rejects the request, otherwise left untouched for downstream
     *                    filters/handlers
     * @param filterChain the remaining filter chain, invoked only when the request is public or
     *                    passes authentication
     * @throws ServletException per {@link jakarta.servlet.Filter#doFilter} contract, if a
     *                          downstream filter/servlet in the chain throws one
     * @throws IOException      if writing the 401 error body fails, or a downstream filter throws
     *                          one
     */
    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();

        if (publicRouteMatcher.isPublic(path)) {
            log.info("{} {} -> public, no JWT required", request.getMethod(), path);
            filterChain.doFilter(request, response);
            return;
        }

        String header = request.getHeader(AUTH_HEADER);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            log.info("{} {} -> 401 (missing bearer token)", request.getMethod(), path);
            errorWriter.writeError(response, HttpStatus.UNAUTHORIZED, "Thiếu access token");
            return;
        }

        String token = header.substring(BEARER_PREFIX.length());
        if (!jwtValidator.isValid(token)) {
            log.info("{} {} -> 401 (invalid or expired token)", request.getMethod(), path);
            errorWriter.writeError(response, HttpStatus.UNAUTHORIZED, "Access token không hợp lệ hoặc đã hết hạn");
            return;
        }

        log.info("{} {} -> authenticated", request.getMethod(), path);
        filterChain.doFilter(request, response);
    }
}
