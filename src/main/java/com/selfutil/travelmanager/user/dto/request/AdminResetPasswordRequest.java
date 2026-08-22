package com.selfutil.travelmanager.user.dto.request;

/**
 * Either {@code phoneNumber} or {@code requestId} must be provided.
 */
public record AdminResetPasswordRequest(String phoneNumber, String requestId) {
}
