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
 * Runs before {@link ProxyForwardingFilter}: rejects unauthenticated calls to protected
 * routes before they ever reach a downstream service (gateway-service/CLAUDE.md §1).
 */
@Component
@Order(1)
public class JwtAuthGlobalFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthGlobalFilter.class);
    private static final String AUTH_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final PublicRouteMatcher publicRouteMatcher;
    private final JwtValidator jwtValidator;
    private final GlobalExceptionHandler errorWriter;

    public JwtAuthGlobalFilter(PublicRouteMatcher publicRouteMatcher, JwtValidator jwtValidator,
                                GlobalExceptionHandler errorWriter) {
        this.publicRouteMatcher = publicRouteMatcher;
        this.jwtValidator = jwtValidator;
        this.errorWriter = errorWriter;
    }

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
