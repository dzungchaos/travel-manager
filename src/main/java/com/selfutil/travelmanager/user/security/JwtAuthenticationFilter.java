package com.selfutil.travelmanager.user.security;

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
 * Servlet filter (layer: security) that reads a bearer JWT from the {@code Authorization}
 * header and, if present and valid, populates the Spring Security context so
 * {@code SecurityConfig}'s {@code anyRequest().authenticated()} rule and
 * {@link com.selfutil.travelmanager.user.security.AuthenticatedUserId} both work.
 *
 * <p>Deliberately permissive when no/invalid token is present: this filter never itself rejects
 * a request (no 401 written here) — it just leaves the security context empty, and Spring
 * Security's own access-control step (configured in {@code SecurityConfig}) is what turns an
 * unauthenticated request into a {@code 401} for protected paths, while public paths
 * ({@code /api/v1/auth/**}, {@code /api/v1/admin/**}) work fine either way.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String AUTH_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider jwtTokenProvider;

    public JwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider) {
        this.jwtTokenProvider = jwtTokenProvider;
    }

    /**
     * Extracts and verifies the bearer token (if any), then sets a
     * {@link UsernamePasswordAuthenticationToken} — whose {@code name} is the stringified user
     * id and whose only granted authority is the single role {@code ROLE_USER} (this app has no
     * finer-grained roles/permissions — see docs/CLAUDE.md §8) — on the current
     * {@link SecurityContextHolder} before continuing the filter chain.
     *
     * @param request     the incoming HTTP request
     * @param response    the HTTP response (unmodified by this filter)
     * @param filterChain the remaining filter chain, always invoked regardless of token validity
     * @throws ServletException propagated from the filter chain
     * @throws IOException      propagated from the filter chain
     */
    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(AUTH_HEADER);

        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length());
            Optional<Long> userId = jwtTokenProvider.resolveUserId(token);

            userId.ifPresent(id -> {
                var authentication = new UsernamePasswordAuthenticationToken(
                        id.toString(), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            });
        }

        filterChain.doFilter(request, response);
    }
}
