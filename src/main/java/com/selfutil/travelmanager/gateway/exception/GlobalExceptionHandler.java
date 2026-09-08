package com.selfutil.travelmanager.gateway.exception;

import com.selfutil.travelmanager.gateway.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

/**
 * Exception/error layer: the shared, uniform JSON error writer used by every filter that needs to
 * short-circuit a request with an error response ({@code JwtAuthGlobalFilter} for 401,
 * {@code ProxyForwardingFilter} for 404/502).
 *
 * <p>Despite the Spring-idiomatic name, this is <strong>not</strong> a
 * {@code @RestControllerAdvice}/{@code @ExceptionHandler}-based handler: the gateway forwards
 * requests through plain Servlet {@code Filter}s (see the {@code filter} package), not Spring MVC
 * controller dispatch, so a real {@code @RestControllerAdvice} would never see these requests at
 * all. This class is instead called explicitly, by name, at each point a filter decides to reject
 * or fail a request — kept as one shared component so every such response has the same JSON shape
 * ({@link ErrorResponse}) and none of them ever leaks a raw stack trace to the client.
 */
@Component
public class GlobalExceptionHandler {

    private final ObjectMapper objectMapper;

    /**
     * @param objectMapper Spring Boot's auto-configured JSON mapper, used to serialize
     *                      {@link ErrorResponse} bodies. Injected rather than instantiated
     *                      directly so this class shares the app's single, centrally configured
     *                      Jackson instance instead of creating its own with different defaults.
     */
    public GlobalExceptionHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Writes a uniform JSON error body directly to the response and sets its status/content type.
     * Called synchronously by a filter at the exact point it decides a request cannot proceed —
     * this method fully commits the response, so the caller must {@code return} immediately
     * afterward without calling {@code filterChain.doFilter(...)}.
     *
     * @param response the in-flight servlet response to write to; must not already be committed
     * @param status   HTTP status to set on the response and embed in the body (e.g.
     *                 {@link HttpStatus#UNAUTHORIZED}, {@link HttpStatus#BAD_GATEWAY})
     * @param message  human-readable, user-safe message explaining the error (never a raw
     *                 exception message or stack trace — see {@link ErrorResponse})
     * @throws IOException if writing to the response's output stream fails (e.g. the client
     *                      disconnected mid-write)
     */
    public void writeError(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        ErrorResponse body = ErrorResponse.of(status.value(), status.getReasonPhrase(), message);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
