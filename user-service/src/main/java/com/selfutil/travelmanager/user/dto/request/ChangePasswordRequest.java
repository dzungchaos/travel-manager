package com.selfutil.travelmanager.user.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body (layer: dto) for {@code PUT /api/v1/users/me/password} — changing password while
 * already logged in, which is why (unlike the forgot-password/admin-reset flow) it requires
 * proof of the current password rather than just an admin override.
 *
 * @param oldPassword must match the caller's current stored hash (checked by
 *                     {@code UserService.changePassword} via {@code PasswordEncoder.matches});
 *                     not size-validated since it's only ever compared, never stored
 * @param newPassword 6–100 chars; hashed with BCrypt before being persisted, replacing
 *                     {@code User.passwordHash}
 */
public record ChangePasswordRequest(
        @NotBlank String oldPassword,
        @NotBlank @Size(min = 6, max = 100, message = "Mật khẩu tối thiểu 6 ký tự") String newPassword) {
}
