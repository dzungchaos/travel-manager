package com.selfutil.travelmanager.finance.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Exception layer: translates every exception this service can throw into the shared HTTP error
 * body shape ({@code {timestamp, status, error, message}}), mirroring the error contract the
 * other services already return so clients can share one error-message extractor across every
 * endpoint of the system.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Handles a missing/not-owned category or transaction.
     *
     * @param ex the thrown {@link CategoryNotFoundException} or {@link TransactionNotFoundException}.
     * @return 404 with {@code ex.getMessage()} as the error message.
     */
    @ExceptionHandler({CategoryNotFoundException.class, TransactionNotFoundException.class})
    public ResponseEntity<Object> handleNotFound(RuntimeException ex) {
        return body(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    /**
     * Handles a business-rule violation ({@link InvalidTransactionException}) or a
     * caller-triggered {@link IllegalArgumentException} (currently: {@code SyncService} rejecting
     * an oversized sync batch).
     *
     * @param ex the thrown exception.
     * @return 400 with {@code ex.getMessage()} as the error message.
     */
    @ExceptionHandler({InvalidTransactionException.class, IllegalArgumentException.class})
    public ResponseEntity<Object> handleBadRequest(RuntimeException ex) {
        return body(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    /**
     * Handles a request to a path this service does not expose, so it returns the same JSON error
     * shape as every other 4xx here instead of Spring's default plain-text 404.
     *
     * @param ex the thrown {@link NoResourceFoundException}.
     * @return 404 with a fixed Vietnamese message.
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Object> handleNoResourceFound(NoResourceFoundException ex) {
        return body(HttpStatus.NOT_FOUND, "Không tìm thấy endpoint này");
    }

    /**
     * A malformed or wrongly-encoded body is the caller's fault, so it must not surface as a 500
     * (found while testing: a request whose UTF-8 was mangled in transit returned "Internal
     * server error", which sends anyone debugging it looking at the server instead of their
     * payload — see this repo's {@code README.md}).
     *
     * @param ex the thrown {@link HttpMessageNotReadableException}; logged at WARN (not ERROR)
     *           since it is a client-input problem, not a server fault.
     * @return 400 with a fixed Vietnamese message.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Object> handleUnreadableBody(HttpMessageNotReadableException ex) {
        log.warn("Body không đọc được: {}", ex.getMessage());
        return body(HttpStatus.BAD_REQUEST, "Nội dung request không hợp lệ (JSON sai định dạng hoặc sai encoding)");
    }

    /**
     * Handles a {@code @Valid} bean-validation failure on a request body.
     *
     * @param ex the thrown {@link MethodArgumentNotValidException}.
     * @return 400 with the first field error, formatted as {@code "<field>: <message>"} (or a
     * generic message if, unexpectedly, there are no field errors).
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Object> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(fieldError -> fieldError.getField() + ": " + fieldError.getDefaultMessage())
                .orElse("Validation failed");
        return body(HttpStatus.BAD_REQUEST, message);
    }

    /**
     * Catch-all for anything not handled above. Logged at ERROR with the full stack trace — never
     * swallowed — because a silent 500 with no server-side trace cost real debugging time on the
     * other services (see {@code gateway-service/README.md}).
     *
     * @param ex the unhandled exception.
     * @return 500 with a fixed English message (deliberately generic — the details go to the log,
     * not the client).
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return body(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error");
    }

    /**
     * Builds the shared error body.
     *
     * @param status  HTTP status to respond with.
     * @param message human-readable explanation.
     * @return a {@code ResponseEntity} with status {@code status} and body {@code {timestamp,
     * status, error, message}}.
     */
    private ResponseEntity<Object> body(HttpStatus status, String message) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("timestamp", Instant.now().toString());
        payload.put("status", status.value());
        payload.put("error", status.getReasonPhrase());
        payload.put("message", message);
        return ResponseEntity.status(status).body(payload);
    }
}
