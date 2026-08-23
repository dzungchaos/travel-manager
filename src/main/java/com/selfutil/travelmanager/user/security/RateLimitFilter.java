package com.selfutil.travelmanager.user.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * Per-IP rate limiting for the public, pre-auth endpoints under /api/v1/auth/** — these have
 * no JWT to key off of, so a client can hammer them freely otherwise. Mitigates password
 * brute-forcing on /login and makes the phone-number enumeration exposed by /register's 409
 * response (distinct "already registered" vs success) impractical to script at scale, without
 * changing that response's wording (family/friends users legitimately need to know to log in
 * instead — see docs/CLAUDE.md's low-friction design philosophy).
 *
 * Counts live in Redis (shared with the rest of the app) keyed by path + client IP, fixed
 * window. IP comes from X-Forwarded-For, which gateway-service now sets to the real client
 * IP (Cf-Connecting-Ip when traffic comes through the Cloudflare Tunnel) before forwarding —
 * see gateway-service's ProxyForwardingFilter — falling back to the raw remote address for
 * direct/local calls that bypass the Gateway (e.g. tests, curl straight at this service).
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final String KEY_PREFIX = "rate_limit:";

    private static final Map<String, RateLimitRule> RULES = Map.of(
            "/api/v1/auth/login", new RateLimitRule(10, Duration.ofMinutes(15)),
            "/api/v1/auth/register", new RateLimitRule(5, Duration.ofHours(1)),
            "/api/v1/auth/forgot-password", new RateLimitRule(3, Duration.ofHours(1)),
            // X-Admin-Key is a static secret with no rotation — this bounds how many guesses
            // an attacker gets per IP per hour if it's ever probed for (see AdminKeyAuthFilter).
            "/api/v1/admin/reset-password", new RateLimitRule(5, Duration.ofHours(1)));

    private final RedisTemplate<String, String> redisTemplate;

    public RateLimitFilter(RedisTemplate<String, String> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return !RULES.containsKey(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {
        RateLimitRule rule = RULES.get(request.getRequestURI());
        String key = KEY_PREFIX + request.getRequestURI() + ":" + resolveClientIp(request);

        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, rule.window());
        }

        if (count != null && count > rule.maxRequests()) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(
                    "{\"timestamp\":\"%s\",\"status\":429,\"error\":\"Too Many Requests\",\"message\":\"Bạn thao tác quá nhanh, vui lòng thử lại sau.\"}"
                            .formatted(Instant.now()));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private record RateLimitRule(int maxRequests, Duration window) {
    }
}
