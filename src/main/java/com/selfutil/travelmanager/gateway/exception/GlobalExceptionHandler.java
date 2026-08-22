package com.selfutil.travelmanager.gateway.exception;

import com.selfutil.travelmanager.gateway.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

/**
 * The gateway forwards requests through plain Servlet Filters (see filter package), not
 * Spring MVC controller dispatch, so a {@code @RestControllerAdvice} would never see these
 * errors. This is the shared, uniform JSON error writer every filter uses instead — keeps
 * the response shape consistent and never leaks a raw stack trace to the client.
 */
@Component
public class GlobalExceptionHandler {

    private final ObjectMapper objectMapper;

    public GlobalExceptionHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void writeError(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        ErrorResponse body = ErrorResponse.of(status.value(), status.getReasonPhrase(), message);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }
}
