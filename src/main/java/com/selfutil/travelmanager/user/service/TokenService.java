package com.selfutil.travelmanager.user.service;

import com.selfutil.travelmanager.user.config.JwtProperties;
import com.selfutil.travelmanager.user.exception.InvalidTokenException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;

/**
 * Issues/validates/revokes opaque refresh tokens backed by Redis, so they can be
 * revoked on logout, password change, or admin password reset.
 *
 * Keys:
 * - refresh_token:{token}          -> userId              (TTL = refresh-token-expiration-days)
 * - user_refresh_tokens:{userId}   -> set of active tokens (index for bulk revocation)
 */
@Service
public class TokenService {

    private static final String REFRESH_TOKEN_PREFIX = "refresh_token:";
    private static final String USER_TOKENS_PREFIX = "user_refresh_tokens:";

    private final RedisTemplate<String, String> redisTemplate;
    private final JwtProperties jwtProperties;

    public TokenService(RedisTemplate<String, String> redisTemplate, JwtProperties jwtProperties) {
        this.redisTemplate = redisTemplate;
        this.jwtProperties = jwtProperties;
    }

    public String issueRefreshToken(Long userId) {
        String token = UUID.randomUUID().toString();
        Duration ttl = Duration.ofDays(jwtProperties.refreshTokenExpirationDays());
        redisTemplate.opsForValue().set(REFRESH_TOKEN_PREFIX + token, userId.toString(), ttl);
        redisTemplate.opsForSet().add(USER_TOKENS_PREFIX + userId, token);
        return token;
    }

    public Long resolveUserId(String refreshToken) {
        String value = redisTemplate.opsForValue().get(REFRESH_TOKEN_PREFIX + refreshToken);
        if (value == null) {
            throw new InvalidTokenException("Refresh token không hợp lệ hoặc đã hết hạn");
        }
        return Long.valueOf(value);
    }

    public void revoke(String refreshToken) {
        String value = redisTemplate.opsForValue().get(REFRESH_TOKEN_PREFIX + refreshToken);
        redisTemplate.delete(REFRESH_TOKEN_PREFIX + refreshToken);
        if (value != null) {
            redisTemplate.opsForSet().remove(USER_TOKENS_PREFIX + value, refreshToken);
        }
    }

    public void revokeAllForUser(Long userId) {
        String userTokensKey = USER_TOKENS_PREFIX + userId;
        Set<String> tokens = redisTemplate.opsForSet().members(userTokensKey);
        if (tokens != null) {
            tokens.forEach(token -> redisTemplate.delete(REFRESH_TOKEN_PREFIX + token));
        }
        redisTemplate.delete(userTokensKey);
    }
}
