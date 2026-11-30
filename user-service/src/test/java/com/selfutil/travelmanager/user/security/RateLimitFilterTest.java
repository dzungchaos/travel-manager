package com.selfutil.travelmanager.user.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RateLimitFilterTest {

    @Mock
    private RedisTemplate<String, String> redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;
    @Mock
    private FilterChain filterChain;

    private RateLimitFilter filter;

    @BeforeEach
    void setUp() {
        filter = new RateLimitFilter(redisTemplate);
    }

    @Test
    void pathNotRateLimited_skipsRedisEntirely_andForwardsToChain() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/users/me");
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verify(redisTemplate, never()).opsForValue();
    }

    @Test
    void underLimit_forwardsToChain_andDoesNotWrite429() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment(anyString())).thenReturn(3L);
        var request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        assertThat(response.getStatus()).isEqualTo(200); // MockHttpServletResponse default, i.e. untouched
    }

    @Test
    void firstRequestInWindow_setsExpiryOnTheCounterKey() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment(anyString())).thenReturn(1L);
        var request = new MockHttpServletRequest("POST", "/api/v1/auth/register");
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(redisTemplate).expire("rate_limit:/api/v1/auth/register:127.0.0.1", Duration.ofHours(1));
    }

    @Test
    void overLimit_writes429_andStopsChain() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment(anyString())).thenReturn(11L); // limit for /login is 10
        var request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getContentAsString()).contains("Too Many Requests");
        // Regression guard: the message body has Vietnamese diacritics — without an explicit
        // UTF-8 charset the servlet container's default encoding mangles them (found via a
        // real run against the gateway, not caught by any mock-based test beforehand).
        assertThat(response.getCharacterEncoding()).isEqualToIgnoringCase("UTF-8");
        verify(filterChain, never()).doFilter(any(), any());
    }

    @Test
    void ratesLimitedPerClientIp_usesXForwardedForHeaderWhenPresent() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment(anyString())).thenReturn(1L);
        var request = new MockHttpServletRequest("POST", "/api/v1/auth/forgot-password");
        request.addHeader("X-Forwarded-For", "203.0.113.5, 10.0.0.1");
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(valueOperations).increment("rate_limit:/api/v1/auth/forgot-password:203.0.113.5");
    }
}
