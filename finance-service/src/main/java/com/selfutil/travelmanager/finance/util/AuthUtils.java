package com.selfutil.travelmanager.finance.util;

import org.springframework.security.core.Authentication;

/**
 * Util layer: single place that knows the JWT subject is the user id, so controllers never parse
 * it inline. Stateless utility class — private constructor, only static methods.
 */
public final class AuthUtils {

    private AuthUtils() {
    }

    /**
     * Extracts the authenticated user's id from the current request's {@link Authentication},
     * which {@link com.selfutil.travelmanager.finance.security.JwtAuthenticationFilter} populated
     * with the JWT subject as the principal name. Called from every controller method that needs
     * to scope its work to the caller.
     *
     * @param authentication the current request's authentication, injected by Spring Security.
     * @return the authenticated user's id.
     * @throws IllegalStateException if {@code authentication} is {@code null} or has no name —
     *                                should not happen for any endpoint that requires
     *                                authentication (see {@code SecurityConfig}), since
     *                                unauthenticated requests are rejected with 401 before
     *                                reaching a controller.
     */
    public static Long currentUserId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            throw new IllegalStateException("Không xác định được người dùng từ token");
        }
        return Long.valueOf(authentication.getName());
    }
}
