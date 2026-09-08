package com.selfutil.travelmanager.user.dto.response;

/**
 * Response body (layer: dto) for {@code POST /api/v1/admin/reset-password} — admin-only, gated
 * by {@code X-Admin-Key} (see {@code AdminController}'s Javadoc for the full security model).
 * Never reuse this DTO on a public/JWT-protected endpoint: it is the only place in the entire
 * API where a plain-text password appears in a response.
 *
 * @param phoneNumber the account whose password was just reset
 * @param newPassword the freshly generated random plain-text password (see
 *                     {@code RandomPasswordGenerator}) — shown here once so the admin can relay
 *                     it to the user manually; the hash is what's actually persisted, this value
 *                     is never stored or logged anywhere
 */
public record AdminResetPasswordResponse(String phoneNumber, String newPassword) {
}
