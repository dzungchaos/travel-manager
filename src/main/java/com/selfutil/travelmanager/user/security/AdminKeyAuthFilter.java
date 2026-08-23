package com.selfutil.travelmanager.user.security;

import com.selfutil.travelmanager.user.config.AdminProperties;
import com.selfutil.travelmanager.user.service.TelegramNotifierService;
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
 * Guards /api/v1/admin/** with a shared-secret header instead of JWT — the admin
 * calls these endpoints directly (Postman/curl), not through a logged-in session.
 *
 * This key is a static secret with no rotation mechanism (docs/ARCHITECTURE.md §14) — full
 * rotation infrastructure would be over-engineering for a single-admin, <50-user app, so the
 * compensating controls here are: constant-time comparison (no timing side-channel), rate
 * limiting on the endpoint itself (see RateLimitFilter), and a real-time Telegram alert to the
 * admin on every mismatch so a leaked/guessed key gets noticed instead of silently exploited.
 */
@Component
public class AdminKeyAuthFilter extends OncePerRequestFilter {

    private static final String ADMIN_KEY_HEADER = "X-Admin-Key";
    private static final String ADMIN_PATH_PREFIX = "/api/v1/admin/";

    private final AdminProperties adminProperties;
    private final TelegramNotifierService telegramNotifierService;

    public AdminKeyAuthFilter(AdminProperties adminProperties, TelegramNotifierService telegramNotifierService) {
        this.adminProperties = adminProperties;
        this.telegramNotifierService = telegramNotifierService;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {
        String providedKey = request.getHeader(ADMIN_KEY_HEADER);
        if (providedKey == null || !constantTimeEquals(providedKey, adminProperties.apiKey())) {
            telegramNotifierService.notifyAdminKeyMismatch(resolveClientIp(request), request.getRequestURI());
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"message\":\"Missing or invalid X-Admin-Key\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return !request.getRequestURI().startsWith(ADMIN_PATH_PREFIX);
    }

    /** Avoids leaking how many leading characters matched via response-time differences. */
    private boolean constantTimeEquals(String provided, String expected) {
        if (expected == null) {
            return false;
        }
        return MessageDigest.isEqual(
                provided.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8));
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
