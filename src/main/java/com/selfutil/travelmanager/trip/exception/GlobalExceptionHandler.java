package com.selfutil.travelmanager.trip.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Central translation from thrown exceptions (anywhere in the controller/service call
 * stack) to the JSON error body every endpoint in this service returns on failure —
 * {@code {timestamp, status, error, message}}. Keeps controllers free of try/catch:
 * a service simply throws a domain exception and this class decides the HTTP status.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Maps every "the referenced thing doesn't exist" domain exception to {@code 404}.
     * Also covers the case where a trip exists but the caller isn't a member — see
     * {@link TripNotFoundException} — so non-members can never distinguish "doesn't
     * exist" from "exists but I can't see it".
     *
     * @param ex the not-found exception; its message is passed through to the client
     * @return {@code 404} with the exception's message as {@code message}
     */
    @ExceptionHandler({TripNotFoundException.class,
            PlaceNotFoundException.class, TripNoteNotFoundException.class})
    public ResponseEntity<Object> handleNotFound(RuntimeException ex) {
        return body(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    /**
     * Maps domain-level "the request is well-formed but violates a business rule" errors
     * to {@code 400} — e.g. custom expense splits that don't sum to the expense amount,
     * adding a non-friend as a trip member, or confirming a settlement payment when
     * nothing is owed. {@link IllegalArgumentException} is included because several
     * services throw it directly for simple one-off validation failures instead of
     * defining a dedicated exception type for every case.
     *
     * @param ex the validation/business-rule exception; its message is passed through
     * @return {@code 400} with the exception's message as {@code message}
     */
    @ExceptionHandler({InvalidExpenseSplitException.class, NotFriendException.class, IllegalArgumentException.class})
    public ResponseEntity<Object> handleBadRequest(RuntimeException ex) {
        return body(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    /**
     * Maps a failed call to user-service (network error, timeout, non-2xx response) to
     * {@code 502 Bad Gateway} — signals to the client that trip-service itself is fine
     * but an upstream dependency it needed (friendship/display-name lookup) failed.
     *
     * @param ex the wrapped external-service failure
     * @return {@code 502} with the exception's message as {@code message}
     */
    @ExceptionHandler(ExternalServiceException.class)
    public ResponseEntity<Object> handleExternalService(ExternalServiceException ex) {
        return body(HttpStatus.BAD_GATEWAY, ex.getMessage());
    }

    /**
     * Maps Spring's "no handler matched this URL" exception to a {@code 404} with a
     * Vietnamese message, instead of letting it fall through to {@link #handleUnexpected}
     * as a misleading {@code 500} — a request to an unknown path is a client error, not
     * a server failure.
     *
     * @param ex the unmatched-route exception (message intentionally not surfaced)
     * @return {@code 404} with a generic "endpoint not found" message
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Object> handleNoResourceFound(NoResourceFoundException ex) {
        return body(HttpStatus.NOT_FOUND, "Không tìm thấy endpoint này");
    }

    /**
     * Maps a failed {@code @Valid @RequestBody} bean-validation check to {@code 400}.
     * Only the first field error is surfaced (field name + its message) to keep the
     * response simple — good enough for this app's low-stakes internal-use forms,
     * where a client re-checks the whole form rather than highlighting every field.
     *
     * @param ex Spring's validation failure, carrying every field error found
     * @return {@code 400} with {@code "<field>: <message>"} for the first failing field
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
     * Catch-all for anything not handled above — a real bug, not a user mistake. Logs
     * the full stack trace server-side (so it's debuggable) but returns a generic
     * message to the client (so internal details never leak in a response body).
     *
     * @param ex the unexpected exception
     * @return {@code 500} with a generic "Internal server error" message
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return body(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error");
    }

    /** Builds the uniform {@code {timestamp, status, error, message}} error body every handler above returns. */
    private ResponseEntity<Object> body(HttpStatus status, String message) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("timestamp", Instant.now().toString());
        payload.put("status", status.value());
        payload.put("error", status.getReasonPhrase());
        payload.put("message", message);
        return ResponseEntity.status(status).body(payload);
    }
}
