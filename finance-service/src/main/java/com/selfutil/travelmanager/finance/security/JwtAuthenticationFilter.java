package com.selfutil.travelmanager.finance.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Security layer: a per-request servlet filter (registered once per request by extending {@link
 * OncePerRequestFilter}) that reads the {@code Authorization: Bearer <token>} header, verifies it
 * via {@link JwtTokenVerifier}, and — if valid — populates Spring Security's {@link
 * SecurityContextHolder} with an authenticated principal whose name is the user id (as a string).
 * Downstream, {@code AuthUtils#currentUserId} reads that principal back out as a {@code Long}.
 *
 * <p>Holds no per-request or per-filter mutable state beyond local variables, so there is nothing
 * here that could leak across requests or need explicit cleanup.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String AUTH_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenVerifier jwtTokenVerifier;

    /** @param jwtTokenVerifier performs the actual signature/claims verification. */
    public JwtAuthenticationFilter(JwtTokenVerifier jwtTokenVerifier) {
        this.jwtTokenVerifier = jwtTokenVerifier;
    }

    /**
     * If the request carries a well-formed, verifiable bearer token, authenticates it into the
     * security context with a single fixed {@code ROLE_USER} authority (this service has no
     * finer-grained roles — every authenticated user has the same permissions over their own
     * data). If the header is missing, malformed, or the token fails verification, the request is
     * simply passed through unauthenticated — {@link
     * com.selfutil.travelmanager.finance.config.SecurityConfig} then rejects it with 401 unless
     * it targets a permitted path (health check).
     *
     * @param request     the incoming HTTP request.
     * @param response    the outgoing HTTP response.
     * @param filterChain the remaining filter chain to continue regardless of authentication
     *                    outcome.
     * @throws ServletException propagated from {@code filterChain.doFilter}.
     * @throws IOException      propagated from {@code filterChain.doFilter}.
     */
    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(AUTH_HEADER);

        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length());
            Optional<Long> userId = jwtTokenVerifier.resolveUserId(token);

            userId.ifPresent(id -> {
                var authentication = new UsernamePasswordAuthenticationToken(
                        id.toString(), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            });
        }

        filterChain.doFilter(request, response);
    }
}
