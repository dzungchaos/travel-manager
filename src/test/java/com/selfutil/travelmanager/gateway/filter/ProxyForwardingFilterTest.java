package com.selfutil.travelmanager.gateway.filter;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Only resolveClientIp is covered here — the rest of the filter is a thin RestClient
 * pass-through not worth mocking the fluent API for.
 */
class ProxyForwardingFilterTest {

    private final ProxyForwardingFilter filter = new ProxyForwardingFilter(null, null, null);

    @Test
    void cfConnectingIpHeader_takesPriorityOverEverythingElse() {
        var request = new MockHttpServletRequest();
        request.addHeader("Cf-Connecting-Ip", "203.0.113.9");
        request.addHeader("X-Forwarded-For", "198.51.100.1");
        request.setRemoteAddr("10.0.0.1");

        assertThat(filter.resolveClientIp(request)).isEqualTo("203.0.113.9");
    }

    @Test
    void noCfHeader_fallsBackToFirstHopOfXForwardedFor() {
        var request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", "198.51.100.1, 10.0.0.1");
        request.setRemoteAddr("10.0.0.1");

        assertThat(filter.resolveClientIp(request)).isEqualTo("198.51.100.1");
    }

    @Test
    void noProxyHeaders_fallsBackToRemoteAddr() {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("192.168.1.3");

        assertThat(filter.resolveClientIp(request)).isEqualTo("192.168.1.3");
    }
}
