package com.selfutil.travelmanager.user.exception;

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
 * Central exception-to-HTTP-response mapping (layer: exception) for every controller in this
 * service. Every response body has the same shape: {@code {timestamp, status, error, message}}
 * (see {@link #body}) — controllers themselves never build error responses directly, they just
 * throw the appropriate domain exception and let this class translate it.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * @param ex the exception, thrown when a user lookup by id/phone/reset-request finds nothing
     * @return {@code 404} with {@code ex.getMessage()} as the error message
     */
    @ExceptionHandler(UserNotFoundException.class)
    public ResponseEntity<Object> handleUserNotFound(UserNotFoundException ex) {
        return body(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    /**
     * @param ex the exception, thrown when a referenced {@code friendshipId} doesn't exist/
     *           doesn't belong to the caller/isn't in the expected state
     * @return {@code 404} with {@code ex.getMessage()} as the error message
     */
    @ExceptionHandler(FriendRequestNotFoundException.class)
    public ResponseEntity<Object> handleFriendRequestNotFound(FriendRequestNotFoundException ex) {
        return body(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    /**
     * @param ex the exception, thrown on login/password-change failure
     * @return {@code 401} with {@code ex.getMessage()} as the error message
     */
    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Object> handleInvalidCredentials(InvalidCredentialsException ex) {
        return body(HttpStatus.UNAUTHORIZED, ex.getMessage());
    }

    /**
     * @param ex the exception, thrown on a missing/invalid/expired refresh token
     * @return {@code 401} with {@code ex.getMessage()} as the error message
     */
    @ExceptionHandler(InvalidTokenException.class)
    public ResponseEntity<Object> handleInvalidToken(InvalidTokenException ex) {
        return body(HttpStatus.UNAUTHORIZED, ex.getMessage());
    }

    /**
     * @param ex the exception, thrown when registering with an already-used phone number
     * @return {@code 409} with {@code ex.getMessage()} as the error message
     */
    @ExceptionHandler(DuplicatePhoneNumberException.class)
    public ResponseEntity<Object> handleDuplicatePhoneNumber(DuplicatePhoneNumberException ex) {
        return body(HttpStatus.CONFLICT, ex.getMessage());
    }

    /**
     * @param ex the exception, thrown for an invalid friend-request state transition
     * @return {@code 409} with {@code ex.getMessage()} as the error message
     */
    @ExceptionHandler(FriendshipException.class)
    public ResponseEntity<Object> handleFriendship(FriendshipException ex) {
        return body(HttpStatus.CONFLICT, ex.getMessage());
    }

    /**
     * Catches ad-hoc input-validation failures raised manually in service code (e.g.
     * {@code FriendService.resolveTarget} when neither {@code phoneNumber} nor
     * {@code displayName} is given, or {@code PasswordResetService} when neither
     * {@code phoneNumber} nor {@code requestId} is given) — as distinct from bean-validation
     * failures on {@code @Valid} request bodies, which go through
     * {@link #handleValidation} instead.
     *
     * @param ex the exception
     * @return {@code 400} with {@code ex.getMessage()} as the error message
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Object> handleIllegalArgument(IllegalArgumentException ex) {
        return body(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    /**
     * Spring throws {@link NoResourceFoundException} when a request path matches no handler at
     * all (e.g. a typo'd path or an unsupported HTTP method) — without this handler it would
     * otherwise fall through to {@link #handleUnexpected} and be misreported as a {@code 500}.
     *
     * @param ex the exception (message intentionally unused — replaced with a generic Vietnamese
     *           message, since Spring's own message is an internal implementation detail)
     * @return {@code 404} with a generic "endpoint not found" message
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Object> handleNoResourceFound(NoResourceFoundException ex) {
        return body(HttpStatus.NOT_FOUND, "Không tìm thấy endpoint này");
    }

    /**
     * Handles Jakarta Bean Validation failures on {@code @Valid}-annotated {@code @RequestBody}
     * parameters (e.g. a blank {@code displayName}, a password shorter than 6 chars, a malformed
     * phone number). Reports only the first field error found, to keep the response simple for
     * this app's small client set rather than aggregating every violation.
     *
     * @param ex the exception, carrying one or more field errors from the failed validation
     * @return {@code 400} with a {@code "field: message"} string as the error message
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
     * Catch-all fallback for anything not handled above (e.g. a Redis connection failure, a
     * runtime bug). Logs the full exception at ERROR level — a previous version of this handler
     * did not log at all, which meant real infrastructure failures left no trace (found while
     * verifying gateway-service integration) — and returns a generic message rather than leaking
     * internal error details to the client.
     *
     * @param ex the unexpected exception
     * @return {@code 500} with a generic error message
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return body(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error");
    }

    /**
     * Builds the uniform error response body shared by every handler above.
     *
     * @param status  the HTTP status to respond with
     * @param message a human-readable (often Vietnamese, user-facing) error message
     * @return a {@code ResponseEntity} with status {@code status} and a JSON body of
     *         {@code {timestamp, status, error, message}}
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
