package com.selfutil.travelmanager.user.security;

import org.springframework.security.core.Authentication;

/**
 * Extracts the caller's numeric user id from the {@link Authentication} that
 * {@link JwtAuthenticationFilter} places in the security context for every request bearing a
 * valid access token.
 *
 * <p>A stateless utility rather than a controller-owned helper: previously this logic lived as
 * a package-visible static method on {@code UserController} and {@code FriendController}
 * statically imported it, which made one controller depend on another for an unrelated,
 * cross-cutting concern (SRP/cohesion violation — "who is the caller" has nothing to do with
 * {@code UserController}'s own responsibility of serving profile endpoints). Any controller that
 * needs the authenticated user's id should call this instead.
 */
public final class AuthenticatedUserId {

    private AuthenticatedUserId() {
    }

    /**
     * Reads the caller's user id out of the current request's authentication.
     *
     * <p>{@link JwtAuthenticationFilter} sets {@code Authentication#getName()} to the stringified
     * JWT subject, which {@link JwtTokenProvider#generateAccessToken} always sets to
     * {@code User.id}. This method just parses that string back into a {@link Long}.
     *
     * @param authentication the authentication for the current request, as injected by Spring
     *                        MVC (never null on an endpoint behind {@code SecurityConfig}'s
     *                        {@code anyRequest().authenticated()} rule)
     * @return the authenticated user's id
     * @throws NumberFormatException if the authentication name is not numeric — should not
     *                                happen in practice, since it is always set from a validated
     *                                token's subject by {@link JwtAuthenticationFilter}
     */
    public static Long resolve(Authentication authentication) {
        return Long.valueOf(authentication.getName());
    }
}
