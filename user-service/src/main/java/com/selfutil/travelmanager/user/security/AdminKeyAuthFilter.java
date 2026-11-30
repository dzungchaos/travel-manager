package com.selfutil.travelmanager.user.security;

import com.selfutil.travelmanager.user.config.AdminProperties;
import com.selfutil.travelmanager.user.service.TelegramNotifierService;
import com.selfutil.travelmanager.user.util.ClientIpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Servlet filter (layer: security) that guards {@code /api/v1/admin/**} with a shared-secret
 * header instead of JWT — the admin calls these endpoints directly (Postman/curl), not through
 * a logged-in session, so there is no access token to check.
 *
 * <p>This key is a static secret with no rotation mechanism (docs/ARCHITECTURE.md §14) — full
 * rotation infrastructure would be over-engineering for a single-admin, &lt;50-user app, so the
 * compensating controls here are: constant-time comparison (no timing side-channel), rate
 * limiting on the endpoint itself (see {@link RateLimitFilter}), and a real-time Telegram alert
 * to the admin on every mismatch so a leaked/guessed key gets noticed instead of silently
 * exploited.
 *
 * <p>Registered in {@code SecurityConfig} before {@code UsernamePasswordAuthenticationFilter} —
 * requests to non-admin paths pass straight through via {@link #shouldNotFilter}.
 */
@Component
public class AdminKeyAuthFilter extends OncePerRequestFilter {

    /** Header the admin (Postman/curl/the Telegram bot's own reset flow) must send. */
    private static final String ADMIN_KEY_HEADER = "X-Admin-Key";

    /** Path prefix this filter applies to; everything else bypasses it entirely. */
    private static final String ADMIN_PATH_PREFIX = "/api/v1/admin/";

    /** Supplies the expected key value, bound from the {@code ADMIN_API_KEY} env var. */
    private final AdminProperties adminProperties;

    /** Used to alert the admin via Telegram whenever a request presents a wrong/missing key. */
    private final TelegramNotifierService telegramNotifierService;

    public AdminKeyAuthFilter(AdminProperties adminProperties, TelegramNotifierService telegramNotifierService) {
        this.adminProperties = adminProperties;
        this.telegramNotifierService = telegramNotifierService;
    }

    /**
     * Compares the request's {@code X-Admin-Key} header against the configured key. On a match,
     * forwards the request unchanged. On a mismatch (including a missing header), short-circuits
     * with {@code 401} and fires a Telegram alert to the admin — see class Javadoc for why this
     * is an acceptable substitute for real key rotation at this app's scale.
     *
     * @param request     the incoming HTTP request
     * @param response    the HTTP response; written to directly (401 + JSON body) on a mismatch
     * @param filterChain the remaining filter chain, invoked only when the key matches
     * @throws ServletException propagated from the filter chain
     * @throws IOException      propagated from the filter chain, or from writing the 401 body
     */
    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {
        String providedKey = request.getHeader(ADMIN_KEY_HEADER);
        if (providedKey == null || !constantTimeEquals(providedKey, adminProperties.apiKey())) {
            telegramNotifierService.notifyAdminKeyMismatch(
                    ClientIpResolver.resolve(request), request.getRequestURI());
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"message\":\"Missing or invalid X-Admin-Key\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    /**
     * @param request the incoming request
     * @return {@code true} (skip this filter) for any path outside {@code /api/v1/admin/**}
     */
    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return !request.getRequestURI().startsWith(ADMIN_PATH_PREFIX);
    }

    /**
     * Constant-time string comparison so response latency doesn't leak how many leading
     * characters of a guessed key matched — a naive {@code String.equals} short-circuits on the
     * first mismatched character, which is a classic timing side-channel for secret comparison.
     *
     * @param provided the key from the {@code X-Admin-Key} header (never null when called)
     * @param expected the configured key ({@code adminProperties.apiKey()})
     * @return {@code true} only if both are non-null and byte-for-byte equal
     */
    private boolean constantTimeEquals(String provided, String expected) {
        if (expected == null) {
            return false;
        }
        return MessageDigest.isEqual(
                provided.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8));
    }
}
