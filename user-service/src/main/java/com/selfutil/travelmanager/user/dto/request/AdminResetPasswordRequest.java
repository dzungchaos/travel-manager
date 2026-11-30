package com.selfutil.travelmanager.user.dto.request;

/**
 * Request body (layer: dto) for {@code POST /api/v1/admin/reset-password}. No bean-validation
 * annotations here — the "at least one of the two" rule can't be expressed as a per-field
 * constraint, so {@code PasswordResetService.resolvePhoneNumber} checks it manually and throws
 * {@code IllegalArgumentException} (→ {@code 400}) when both are blank.
 *
 * @param phoneNumber resets this phone number's password directly, skipping any Redis
 *                     reset-request lookup; takes precedence over {@code requestId} when both
 *                     are given
 * @param requestId    the {@code requestId} from a prior {@code POST /auth/forgot-password} call
 *                      (as included in the Telegram notification) — resolved to a phone number
 *                      via the matching Redis hash
 */
public record AdminResetPasswordRequest(String phoneNumber, String requestId) {
}
