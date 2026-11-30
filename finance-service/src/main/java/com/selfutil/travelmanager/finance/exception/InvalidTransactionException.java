package com.selfutil.travelmanager.finance.exception;

/**
 * Exception layer: thrown when a transaction create/update request is structurally valid (passes
 * bean validation) but violates a cross-field business rule — currently, referencing a category
 * whose {@code kind} does not match the transaction's own {@code kind} (or a category that
 * doesn't exist/isn't owned by the caller). Thrown by {@code TransactionService#apply}. Mapped to
 * HTTP 400 by {@link GlobalExceptionHandler#handleBadRequest}.
 */
public class InvalidTransactionException extends RuntimeException {
    /** @param message user-facing (Vietnamese) explanation returned in the error response body. */
    public InvalidTransactionException(String message) {
        super(message);
    }
}
