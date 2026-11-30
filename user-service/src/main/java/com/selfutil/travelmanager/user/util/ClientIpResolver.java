package com.selfutil.travelmanager.user.util;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Resolves the "real" client IP address of an incoming HTTP request, for use in logging,
 * rate-limiting keys, and security alerts (see {@code security.RateLimitFilter} and
 * {@code security.AdminKeyAuthFilter}).
 *
 * <p>Extracted as a single shared implementation because both filters need the exact same
 * logic and previously duplicated it verbatim — a plain static utility (no Spring dependency
 * beyond the servlet API) so it stays trivially portable to another service/project, per the
 * project's module-hoá/reuse convention.
 */
public final class ClientIpResolver {

    private static final String FORWARDED_FOR_HEADER = "X-Forwarded-For";

    private ClientIpResolver() {
    }

    /**
     * Resolves the client IP, preferring the {@code X-Forwarded-For} header over the raw socket
     * address — this service normally sits behind {@code gateway-service}, which sets that header
     * to the real client IP (from {@code Cf-Connecting-Ip} when traffic arrives via the Cloudflare
     * Tunnel) before forwarding the request. When the header carries a comma-separated chain (as
     * set by intermediate proxies), only the first entry — the original client — is used.
     *
     * @param request the incoming HTTP request
     * @return the resolved client IP; falls back to {@link HttpServletRequest#getRemoteAddr()}
     *         when {@code X-Forwarded-For} is absent or blank (e.g. direct/local calls that
     *         bypass the Gateway, such as tests or curl straight at this service)
     */
    public static String resolve(HttpServletRequest request) {
        String forwardedFor = request.getHeader(FORWARDED_FOR_HEADER);
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
