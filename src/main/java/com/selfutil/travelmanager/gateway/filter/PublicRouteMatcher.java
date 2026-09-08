package com.selfutil.travelmanager.gateway.filter;

import org.springframework.stereotype.Component;

/**
 * Filter layer: the allowlist of route prefixes that pass through {@code JwtAuthGlobalFilter}
 * without a JWT check (gateway-service/CLAUDE.md §1/§5):
 * <ul>
 *   <li>{@code /api/v1/auth/**} — register/login/forgot-password/refresh/logout are inherently
 *       pre-login (a client without a token must still be able to reach them).</li>
 *   <li>{@code /api/v1/admin/**} — the gateway must NOT apply JWT here; user-service alone
 *       gatekeeps these via the {@code X-Admin-Key} header, so the gateway just forwards them
 *       untouched (docs/CLAUDE.md §5).</li>
 *   <li>{@code /actuator/health} — operational endpoint, not part of the business API.</li>
 * </ul>
 */
@Component
public class PublicRouteMatcher {

    /**
     * Called by {@code JwtAuthGlobalFilter} once per request to decide whether it may skip the
     * Authorization header/JWT check entirely.
     *
     * @param path the request URI path (e.g. {@code request.getRequestURI()})
     * @return {@code true} if {@code path} starts with {@code /api/v1/auth/}, {@code /api/v1/admin/}
     *         or {@code /actuator/health} — i.e. no access token is required to call it
     */
    public boolean isPublic(String path) {
        return path.startsWith("/api/v1/auth/")
                || path.startsWith("/api/v1/admin/")
                || path.startsWith("/actuator/health");
    }
}
