package com.selfutil.travelmanager.user.exception;

/**
 * Thrown whenever a lookup by id or phone number finds no matching user, or a forgot-password/
 * admin-reset request references a phone number or {@code requestId} that doesn't resolve to
 * one — see {@code UserService}, {@code FriendService.resolveTarget}, and
 * {@code PasswordResetService}. Mapped by {@link GlobalExceptionHandler#handleUserNotFound} to
 * HTTP {@code 404 Not Found}.
 */
public class UserNotFoundException extends RuntimeException {
    public UserNotFoundException(String message) {
        super(message);
    }
}
