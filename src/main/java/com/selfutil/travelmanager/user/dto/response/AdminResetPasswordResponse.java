package com.selfutil.travelmanager.user.dto.response;

/**
 * Admin-only response — carries the new plain-text password so the admin can
 * relay it to the user manually. Never reuse this DTO on a public endpoint.
 */
public record AdminResetPasswordResponse(String phoneNumber, String newPassword) {
}
