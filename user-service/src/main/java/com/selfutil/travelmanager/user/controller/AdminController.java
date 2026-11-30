package com.selfutil.travelmanager.user.controller;

import com.selfutil.travelmanager.user.dto.request.AdminResetPasswordRequest;
import com.selfutil.travelmanager.user.dto.response.AdminResetPasswordResponse;
import com.selfutil.travelmanager.user.service.PasswordResetService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller (layer: controller) for admin-only endpoints. <strong>Security model:</strong>
 * every endpoint here is gated by the {@code X-Admin-Key} header (checked in
 * {@code security.AdminKeyAuthFilter} against the {@code ADMIN_API_KEY} env var via
 * constant-time comparison), <em>not</em> by JWT — {@code SecurityConfig} explicitly
 * {@code permitAll()}s {@code /api/v1/admin/**} so Spring Security's normal authentication never
 * applies here; {@code gateway-service} forwards this prefix to user-service unmodified, without
 * imposing its own JWT check, and the admin is expected to call it directly (Postman/curl), not
 * from a logged-in session in the web-app/mobile-app clients. A wrong or missing key gets a
 * {@code 401} and triggers a real-time Telegram alert to the admin (see
 * {@code AdminKeyAuthFilter}); the endpoint is additionally rate-limited (see
 * {@code RateLimitFilter}) to bound brute-force attempts against the key.
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final PasswordResetService passwordResetService;

    public AdminController(PasswordResetService passwordResetService) {
        this.passwordResetService = passwordResetService;
    }

    /**
     * {@code POST /api/v1/admin/reset-password} — resets a user's password to a freshly
     * generated random value and returns it in plain text, for the admin to relay to the user
     * manually (e.g. via Telegram/SMS/phone call) since this app has no email/SMS OTP channel.
     *
     * <p>Called when: the admin, having received a "🔑 Yêu cầu quên mật khẩu" Telegram message
     * from {@code TelegramNotifierService}, calls this endpoint directly (or presses the
     * message's inline button, which internally invokes the same
     * {@code PasswordResetService.resetPassword} — see {@code TelegramUpdatePoller}). Not called
     * by web-app/mobile-app at all — those clients only ever hit
     * {@code POST /api/v1/auth/forgot-password} to create the request.
     *
     * @param request either {@code phoneNumber} (reset directly, no request lookup) or
     *                 {@code requestId} (resolves the phone number from the matching
     *                 {@code PasswordResetService.createResetRequest} record in Redis) — at
     *                 least one is required
     * @return {@code 200} with {@link AdminResetPasswordResponse} ({@code phoneNumber},
     *         {@code newPassword} in plain text — never logged, never returned by any other
     *         endpoint)
     * @throws com.selfutil.travelmanager.user.exception.UserNotFoundException mapped to
     *         {@code 404} when the phone number doesn't match a user, or the {@code requestId}
     *         doesn't exist/has expired (24h TTL) — the Redis key is auto-deleted on that path
     * @throws IllegalArgumentException mapped to {@code 400} when neither {@code phoneNumber}
     *         nor {@code requestId} is provided
     */
    @PostMapping("/reset-password")
    public ResponseEntity<AdminResetPasswordResponse> resetPassword(@RequestBody AdminResetPasswordRequest request) {
        return ResponseEntity.ok(passwordResetService.resetPassword(request.phoneNumber(), request.requestId()));
    }
}
