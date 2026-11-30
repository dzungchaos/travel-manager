package com.selfutil.travelmanager.user.service;

import com.selfutil.travelmanager.user.config.JwtProperties;
import com.selfutil.travelmanager.user.exception.InvalidTokenException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;

/**
 * Business-logic service (layer: service) that issues/validates/revokes opaque refresh tokens
 * backed by Redis, so they can be revoked on logout, password change, or admin password reset —
 * something a stateless self-verifying JWT alone could never support. Access tokens (JWTs) are a
 * completely separate concern handled by {@link com.selfutil.travelmanager.user.security.JwtTokenProvider};
 * this class only ever deals with the long-lived refresh side.
 *
 * <p>Redis key layout (both under the shared {@code RedisTemplate<String,String>} — see
 * {@code RedisConfig}):
 * <ul>
 *   <li>{@code refresh_token:{token}} → {@code userId} (string), TTL =
 *       {@code refreshTokenExpirationDays} — the token itself is the lookup key, so validating
 *       a token is a single {@code GET}</li>
 *   <li>{@code user_refresh_tokens:{userId}} → Redis set of that user's currently active
 *       tokens — a secondary index that exists purely to make {@link #revokeAllForUser} an
 *       O(active tokens for that user) operation instead of requiring a full key scan</li>
 * </ul>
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

    /**
     * Generates a new opaque refresh token, stores its owning user id in Redis with a TTL, and
     * indexes it under that user's token set. Called by {@code AuthService.issueTokens} after
     * every register/login/refresh.
     *
     * @param userId the user this token authenticates as
     * @return the new refresh token (a random UUID string)
     */
    public String issueRefreshToken(Long userId) {
        String token = UUID.randomUUID().toString();
        Duration ttl = Duration.ofDays(jwtProperties.refreshTokenExpirationDays());
        redisTemplate.opsForValue().set(REFRESH_TOKEN_PREFIX + token, userId.toString(), ttl);
        redisTemplate.opsForSet().add(USER_TOKENS_PREFIX + userId, token);
        return token;
    }

    /**
     * Looks up the user id a refresh token was issued for. Called by
     * {@code AuthService.refresh} to identify who is refreshing.
     *
     * @param refreshToken the token to resolve
     * @return the owning user's id
     * @throws InvalidTokenException if the token is unknown to Redis — either it never existed,
     *                                it expired (TTL elapsed), or it was already revoked (logout,
     *                                password change, admin reset, or a prior refresh rotation)
     */
    public Long resolveUserId(String refreshToken) {
        String value = redisTemplate.opsForValue().get(REFRESH_TOKEN_PREFIX + refreshToken);
        if (value == null) {
            throw new InvalidTokenException("Refresh token không hợp lệ hoặc đã hết hạn");
        }
        return Long.valueOf(value);
    }

    /**
     * Revokes one specific refresh token — deletes its Redis entry and removes it from its
     * owning user's token-set index. A no-op (not an error) if the token is already
     * unknown/expired, so callers like {@code AuthService.logout} can call this unconditionally.
     *
     * @param refreshToken the token to revoke
     */
    public void revoke(String refreshToken) {
        String value = redisTemplate.opsForValue().get(REFRESH_TOKEN_PREFIX + refreshToken);
        redisTemplate.delete(REFRESH_TOKEN_PREFIX + refreshToken);
        if (value != null) {
            redisTemplate.opsForSet().remove(USER_TOKENS_PREFIX + value, refreshToken);
        }
    }

    /**
     * Revokes every active refresh token belonging to a user in one call — i.e. logs them out
     * everywhere. Called after {@code UserService.changePassword} and
     * {@code PasswordResetService.resetPassword}, so a stolen session (or the user's own other
     * devices) cannot keep refreshing with the old credentials after a password change/reset.
     *
     * <p>Algorithm: reads the full token set for {@code userId}, deletes each token's own Redis
     * entry individually, then deletes the index set itself.
     *
     * @param userId the user whose refresh tokens should all be invalidated
     */
    public void revokeAllForUser(Long userId) {
        String userTokensKey = USER_TOKENS_PREFIX + userId;
        Set<String> tokens = redisTemplate.opsForSet().members(userTokensKey);
        if (tokens != null) {
            tokens.forEach(token -> redisTemplate.delete(REFRESH_TOKEN_PREFIX + token));
        }
        redisTemplate.delete(userTokensKey);
    }
}
