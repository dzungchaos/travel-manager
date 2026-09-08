package com.selfutil.travelmanager.trip.security;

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
 * Layer: security. Runs once per request (before Spring Security's default auth filters,
 * wired in {@code SecurityConfig}), extracting and verifying the {@code Authorization}
 * header's JWT via {@link JwtTokenVerifier} and populating the {@code SecurityContext} with
 * the resolved user id if valid. A missing/invalid/unparseable token simply results in no
 * authentication being set (request proceeds unauthenticated) — {@code SecurityConfig}'s
 * {@code anyRequest().authenticated()} rule is what actually rejects it with {@code 401}, not
 * this filter.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String AUTH_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenVerifier jwtTokenVerifier;

    public JwtAuthenticationFilter(JwtTokenVerifier jwtTokenVerifier) {
        this.jwtTokenVerifier = jwtTokenVerifier;
    }

    /**
     * Reads the {@code Authorization: Bearer <token>} header (if present), verifies it via
     * {@link JwtTokenVerifier#resolveUserId}, and — only on success — sets a
     * {@link UsernamePasswordAuthenticationToken} on the {@code SecurityContext} whose
     * principal name is the resolved user id (as a string) and whose sole authority is
     * {@code ROLE_USER}. Always continues the filter chain regardless of outcome.
     *
     * @param request     the incoming HTTP request
     * @param response    the outgoing HTTP response
     * @param filterChain the remaining filter chain to continue
     * @throws ServletException propagated from {@code filterChain.doFilter}
     * @throws IOException      propagated from {@code filterChain.doFilter}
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
