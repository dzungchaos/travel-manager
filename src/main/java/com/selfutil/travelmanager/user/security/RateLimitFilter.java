package com.selfutil.travelmanager.user.security;

import com.selfutil.travelmanager.user.util.ClientIpResolver;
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
 * Servlet filter (layer: security) providing per-IP rate limiting for the public, pre-auth
 * endpoints under {@code /api/v1/auth/**} (plus the admin reset endpoint) — these have no JWT
 * to key off of, so a client can hammer them freely otherwise. Mitigates password brute-forcing
 * on {@code /login} and makes the phone-number enumeration exposed by {@code /register}'s 409
 * response (distinct "already registered" vs success) impractical to script at scale, without
 * changing that response's wording (family/friends users legitimately need to know to log in
 * instead — see docs/CLAUDE.md's low-friction design philosophy).
 *
 * <p>Counts live in Redis (shared with the rest of the app) keyed by path + client IP, fixed
 * window (see {@link #doFilterInternal} for the exact algorithm). IP comes from
 * {@code X-Forwarded-For} via {@link ClientIpResolver}, which gateway-service sets to the real
 * client IP ({@code Cf-Connecting-Ip} when traffic comes through the Cloudflare Tunnel) before
 * forwarding — see gateway-service's {@code ProxyForwardingFilter} — falling back to the raw
 * remote address for direct/local calls that bypass the Gateway (e.g. tests, curl straight at
 * this service).
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    /** Redis key prefix for rate-limit counters, namespacing them from other app data. */
    private static final String KEY_PREFIX = "rate_limit:";

    /**
     * Static map of rate-limited path to its (max requests, fixed window) rule. A request path
     * not present here bypasses this filter entirely (see {@link #shouldNotFilter}).
     */
    private static final Map<String, RateLimitRule> RULES = Map.of(
            "/api/v1/auth/login", new RateLimitRule(10, Duration.ofMinutes(15)),
            "/api/v1/auth/register", new RateLimitRule(5, Duration.ofHours(1)),
            "/api/v1/auth/forgot-password", new RateLimitRule(3, Duration.ofHours(1)),
            // X-Admin-Key is a static secret with no rotation — this bounds how many guesses
            // an attacker gets per IP per hour if it's ever probed for (see AdminKeyAuthFilter).
            "/api/v1/admin/reset-password", new RateLimitRule(5, Duration.ofHours(1)));

    /** Backs the fixed-window counters; shared {@code RedisTemplate} bean (see RedisConfig). */
    private final RedisTemplate<String, String> redisTemplate;

    public RateLimitFilter(RedisTemplate<String, String> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * @param request the incoming request
     * @return {@code true} (skip this filter) unless the exact request path is a key in
     *         {@link #RULES}
     */
    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return !RULES.containsKey(request.getRequestURI());
    }

    /**
     * Fixed-window rate-limit algorithm: builds a Redis key from the request path and resolved
     * client IP, atomically increments its counter (Redis {@code INCR}), and — only on the very
     * first increment of a window (counter value {@code 1}) — sets that key's TTL to the rule's
     * window length so the counter self-resets once the window elapses. If the post-increment
     * count exceeds the rule's {@code maxRequests}, the request is rejected with {@code 429} and
     * never reaches the rest of the filter chain; otherwise it is forwarded normally.
     *
     * @param request     the incoming HTTP request
     * @param response    the HTTP response; written to directly (429 + JSON body) when the
     *                    caller has exceeded their quota for the current window
     * @param filterChain the remaining filter chain, invoked only when under the limit
     * @throws ServletException propagated from the filter chain
     * @throws IOException      propagated from the filter chain, or from writing the 429 body
     */
    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {
        RateLimitRule rule = RULES.get(request.getRequestURI());
        String key = KEY_PREFIX + request.getRequestURI() + ":" + ClientIpResolver.resolve(request);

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

    /**
     * One rate-limit rule: how many requests a single client IP may make to one path within
     * {@code window} before subsequent requests are rejected with {@code 429}.
     *
     * @param maxRequests requests allowed per window (inclusive — the request that pushes the
     *                     counter past this value is the first one rejected)
     * @param window      fixed-window length; the Redis counter key expires after this long,
     *                     measured from the first request in the window (not a sliding window)
     */
    private record RateLimitRule(int maxRequests, Duration window) {
    }
}
