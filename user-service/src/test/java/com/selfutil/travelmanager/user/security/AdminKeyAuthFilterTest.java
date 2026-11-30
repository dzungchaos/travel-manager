package com.selfutil.travelmanager.user.security;

import com.selfutil.travelmanager.user.config.AdminProperties;
import com.selfutil.travelmanager.user.service.TelegramNotifierService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AdminKeyAuthFilterTest {

    private static final String REAL_KEY = "real-admin-key-123";

    @Mock
    private TelegramNotifierService telegramNotifierService;
    @Mock
    private FilterChain filterChain;

    private AdminKeyAuthFilter filter;

    @BeforeEach
    void setUp() {
        filter = new AdminKeyAuthFilter(new AdminProperties(REAL_KEY), telegramNotifierService);
    }

    @Test
    void correctKey_forwardsToChain_andDoesNotAlert() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/v1/admin/reset-password");
        request.addHeader("X-Admin-Key", REAL_KEY);
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verify(telegramNotifierService, never()).notifyAdminKeyMismatch(any(), any());
    }

    @Test
    void missingKey_writes401_stopsChain_andAlertsAdmin() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/v1/admin/reset-password");
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(401);
        verify(filterChain, never()).doFilter(any(), any());
        verify(telegramNotifierService).notifyAdminKeyMismatch(any(), any());
    }

    @Test
    void wrongKey_writes401_stopsChain_andAlertsAdmin() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/v1/admin/reset-password");
        request.addHeader("X-Admin-Key", "guessed-wrong-key");
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(401);
        verify(filterChain, never()).doFilter(any(), any());
        verify(telegramNotifierService).notifyAdminKeyMismatch("127.0.0.1", "/api/v1/admin/reset-password");
    }

    @Test
    void nonAdminPath_skipsFilterEntirely() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/users/me");
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verify(telegramNotifierService, never()).notifyAdminKeyMismatch(any(), any());
    }
}
