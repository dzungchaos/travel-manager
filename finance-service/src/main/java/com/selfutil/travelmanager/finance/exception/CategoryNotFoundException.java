package com.selfutil.travelmanager.finance.exception;

/**
 * Exception layer: thrown when a category id does not resolve to a row owned by the caller —
 * either it never existed, belongs to a different user, or the caller supplied a wrong id.
 * Thrown by {@code CategoryService#requireOwned}, used from {@code updateCategory} and {@code
 * deleteCategory}. Mapped to HTTP 404 by {@link GlobalExceptionHandler#handleNotFound}.
 */
public class CategoryNotFoundException extends RuntimeException {
    /** @param message user-facing (Vietnamese) explanation returned in the error response body. */
    public CategoryNotFoundException(String message) {
        super(message);
    }
}
