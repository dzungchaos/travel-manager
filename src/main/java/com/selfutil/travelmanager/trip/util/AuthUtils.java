package com.selfutil.travelmanager.trip.util;

import org.springframework.security.core.Authentication;

/**
 * Layer: util. Small stateless helper shared by every controller to extract the caller's
 * user id from the Spring Security {@link Authentication} populated by
 * {@code JwtAuthenticationFilter} — avoids repeating the same
 * {@code Long.valueOf(authentication.getName())} call in each controller method. A plain
 * pure function with no dependencies, so it stays trivially reusable if a future controller
 * (or another service in this polyrepo) needs the same extraction.
 */
public final class AuthUtils {

    private AuthUtils() {
    }

    /**
     * @param authentication the current request's authentication, as populated by
     *                       {@code JwtAuthenticationFilter} (its principal name is always
     *                       the JWT subject, a stringified user id)
     * @return the caller's user id
     * @throws NumberFormatException if the authentication's principal name isn't a valid
     *         {@code Long} (should not happen in practice, since only
     *         {@code JwtTokenVerifier}-validated numeric subjects ever populate it)
     */
    public static Long currentUserId(Authentication authentication) {
        return Long.valueOf(authentication.getName());
    }
}
