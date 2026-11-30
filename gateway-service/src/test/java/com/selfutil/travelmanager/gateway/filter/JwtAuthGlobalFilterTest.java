package com.selfutil.travelmanager.gateway.filter;

import com.selfutil.travelmanager.gateway.exception.GlobalExceptionHandler;
import com.selfutil.travelmanager.gateway.security.JwtValidator;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthGlobalFilterTest {

    @Mock
    private PublicRouteMatcher publicRouteMatcher;
    @Mock
    private JwtValidator jwtValidator;
    @Mock
    private GlobalExceptionHandler errorWriter;
    @Mock
    private FilterChain filterChain;

    private JwtAuthGlobalFilter filter;

    @BeforeEach
    void setUp() {
        filter = new JwtAuthGlobalFilter(publicRouteMatcher, jwtValidator, errorWriter);
    }

    @Test
    void publicRoute_skipsAuthCheck_andForwardsToChain() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        var response = new MockHttpServletResponse();
        when(publicRouteMatcher.isPublic("/api/v1/auth/login")).thenReturn(true);

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verify(errorWriter, never()).writeError(any(), any(), any());
    }

    @Test
    void protectedRoute_missingAuthorizationHeader_writes401AndStopsChain() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/users/me");
        var response = new MockHttpServletResponse();
        when(publicRouteMatcher.isPublic("/api/v1/users/me")).thenReturn(false);

        filter.doFilter(request, response, filterChain);

        verify(errorWriter).writeError(eq(response), eq(HttpStatus.UNAUTHORIZED), any());
        verify(filterChain, never()).doFilter(any(), any());
    }

    @Test
    void protectedRoute_headerWithoutBearerPrefix_writes401() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/users/me");
        request.addHeader("Authorization", "not-a-bearer-token");
        var response = new MockHttpServletResponse();
        when(publicRouteMatcher.isPublic("/api/v1/users/me")).thenReturn(false);

        filter.doFilter(request, response, filterChain);

        verify(errorWriter).writeError(eq(response), eq(HttpStatus.UNAUTHORIZED), any());
        verify(filterChain, never()).doFilter(any(), any());
    }

    @Test
    void protectedRoute_expiredOrBadSignatureToken_writes401AndStopsChain() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/users/me");
        request.addHeader("Authorization", "Bearer expired-or-bad-signature-token");
        var response = new MockHttpServletResponse();
        when(publicRouteMatcher.isPublic("/api/v1/users/me")).thenReturn(false);
        when(jwtValidator.isValid("expired-or-bad-signature-token")).thenReturn(false);

        filter.doFilter(request, response, filterChain);

        verify(errorWriter).writeError(eq(response), eq(HttpStatus.UNAUTHORIZED), any());
        verify(filterChain, never()).doFilter(any(), any());
    }

    @Test
    void protectedRoute_validToken_forwardsToChainWithoutError() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/users/me");
        request.addHeader("Authorization", "Bearer valid-token");
        var response = new MockHttpServletResponse();
        when(publicRouteMatcher.isPublic("/api/v1/users/me")).thenReturn(false);
        when(jwtValidator.isValid("valid-token")).thenReturn(true);

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verify(errorWriter, never()).writeError(any(), any(), any());
    }
}
