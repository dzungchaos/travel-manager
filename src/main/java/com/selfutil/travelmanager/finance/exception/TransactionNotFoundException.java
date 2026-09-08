package com.selfutil.travelmanager.finance.exception;

/**
 * Exception layer: thrown when a transaction id does not resolve to a live row owned by the
 * caller — it never existed, belongs to a different user, or is already soft-deleted. Thrown by
 * {@code TransactionService#requireOwned}, used from {@code update} and {@code delete}. Mapped to
 * HTTP 404 by {@link GlobalExceptionHandler#handleNotFound}.
 */
public class TransactionNotFoundException extends RuntimeException {
    /** @param message user-facing (Vietnamese) explanation returned in the error response body. */
    public TransactionNotFoundException(String message) {
        super(message);
    }
}
