package com.selfutil.travelmanager.gateway.dto;

import java.time.Instant;

/**
 * DTO layer: the uniform JSON error body returned by every error path the gateway itself
 * generates (401 from {@code JwtAuthGlobalFilter}, 404/502 from {@code ProxyForwardingFilter}),
 * written via {@code GlobalExceptionHandler#writeError}. Downstream service errors are NOT
 * wrapped in this shape — those are forwarded to the client byte-for-byte as-is, since the
 * gateway does not (and must not) reinterpret business-level error bodies it doesn't own.
 *
 * @param timestamp server time the error was generated, set automatically by {@link #of}
 * @param status    HTTP status code as an int (e.g. {@code 401}, {@code 404}, {@code 502}) —
 *                  duplicated from the actual HTTP response status line so clients that only
 *                  inspect the body still see it
 * @param error     the HTTP reason phrase for {@code status} (e.g. {@code "Unauthorized"}),
 *                  sourced from {@link org.springframework.http.HttpStatus#getReasonPhrase()}
 * @param message   human-readable explanation of what went wrong, in Vietnamese to match this
 *                  app's user-facing text elsewhere (e.g. {@code "Access token không hợp lệ hoặc
 *                  đã hết hạn"}) — safe to show directly to the end user, never a raw exception
 *                  message or stack trace
 */
public record ErrorResponse(Instant timestamp, int status, String error, String message) {

    /**
     * Builds an {@link ErrorResponse} stamped with the current server time. This is the only way
     * callers construct one — the canonical (all-args) constructor is still available but callers
     * should prefer this factory so {@code timestamp} is always "now" rather than accidentally
     * stale or omitted.
     *
     * @param status  HTTP status code to embed in the body (should match the actual response
     *                status set on the {@code HttpServletResponse})
     * @param error   HTTP reason phrase for {@code status}
     * @param message human-readable, user-safe error message
     * @return a new {@link ErrorResponse} with {@link #timestamp} set to {@link Instant#now()}
     */
    public static ErrorResponse of(int status, String error, String message) {
        return new ErrorResponse(Instant.now(), status, error, message);
    }
}
