package com.selfutil.travelmanager.user.service;

import com.selfutil.travelmanager.user.config.JwtProperties;
import com.selfutil.travelmanager.user.exception.InvalidTokenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Characterization tests: they pin how refresh tokens are stored, resolved and revoked in Redis
 * today. Revocation is what ends a stolen session on logout or a password change, and the other
 * user-service tests only use a mocked TokenService, so they wouldn't notice if it broke. */
@ExtendWith(MockitoExtension.class)
class TokenServiceTest {

    private static final Long USER_ID = 7L;
    private static final long REFRESH_TOKEN_DAYS = 30;

    @Mock
    private RedisTemplate<String, String> redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;
    @Mock
    private SetOperations<String, String> setOperations;

    private TokenService tokenService;

    @BeforeEach
    void setUp() {
        tokenService = new TokenService(redisTemplate,
                new JwtProperties("unused-private-key", "unused-public-key", 15, REFRESH_TOKEN_DAYS));
    }

    @Test
    void issueRefreshToken_storesItsUserForTheConfiguredDays_andListsItUnderThatUser() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);

        String token = tokenService.issueRefreshToken(USER_ID);

        assertThat(UUID.fromString(token)).hasToString(token);
        verify(valueOperations).set("refresh_token:" + token, "7", Duration.ofDays(REFRESH_TOKEN_DAYS));
        verify(setOperations).add("user_refresh_tokens:7", token);
    }

    @Test
    void issueRefreshToken_givesANewTokenEachTime() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);

        assertThat(tokenService.issueRefreshToken(USER_ID)).isNotEqualTo(tokenService.issueRefreshToken(USER_ID));
    }

    @Test
    void resolveUserId_storedToken_givesItsUser() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("refresh_token:abc")).thenReturn("7");

        assertThat(tokenService.resolveUserId("abc")).isEqualTo(USER_ID);
    }

    /** Redis has no entry for a token that never existed, has expired, or was revoked. */
    @Test
    void resolveUserId_unknownExpiredOrRevokedToken_isRejected() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("refresh_token:abc")).thenReturn(null);

        assertThatThrownBy(() -> tokenService.resolveUserId("abc")).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void revoke_storedToken_deletesIt_andRemovesItFromItsUsersList() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(valueOperations.get("refresh_token:abc")).thenReturn("7");

        tokenService.revoke("abc");

        verify(redisTemplate).delete("refresh_token:abc");
        verify(setOperations).remove("user_refresh_tokens:7", "abc");
    }

    /** Logout calls this unconditionally, so a token that is already gone is not an error. */
    @Test
    void revoke_unknownToken_isNoError() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("refresh_token:abc")).thenReturn(null);

        tokenService.revoke("abc");

        verify(redisTemplate).delete("refresh_token:abc");
        verify(redisTemplate, never()).opsForSet();
    }

    @Test
    void revokeAllForUser_deletesEveryTokenOfTheUser_andTheirList() {
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.members("user_refresh_tokens:7")).thenReturn(Set.of("t1", "t2"));

        tokenService.revokeAllForUser(USER_ID);

        verify(redisTemplate).delete("refresh_token:t1");
        verify(redisTemplate).delete("refresh_token:t2");
        verify(redisTemplate).delete("user_refresh_tokens:7");
        verify(redisTemplate, times(3)).delete(anyString());
    }

    @Test
    void revokeAllForUser_userWithNoTokens_onlyDeletesTheirList() {
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.members("user_refresh_tokens:7")).thenReturn(Set.of());

        tokenService.revokeAllForUser(USER_ID);

        verify(redisTemplate).delete("user_refresh_tokens:7");
        verify(redisTemplate, times(1)).delete(anyString());
    }
}
