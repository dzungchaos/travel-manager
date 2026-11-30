package com.selfutil.travelmanager.user.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request body (layer: dto) for {@code POST /api/v1/auth/register}.
 *
 * @param phoneNumber must match {@code ^[0-9+][0-9]{7,14}$} (optional leading {@code +}, 8–15
 *                     digits total) and must not already belong to another account (checked by
 *                     {@code AuthService.register}, not expressible as a bean-validation
 *                     constraint since it requires a DB lookup)
 * @param password    6–100 chars; hashed with BCrypt before being persisted, never stored or
 *                     logged in plain text
 * @param displayName shown to friends/trip members; max 100 chars, not required to be unique
 */
public record RegisterRequest(
        @NotBlank
        @Pattern(regexp = "^[0-9+][0-9]{7,14}$", message = "Số điện thoại không hợp lệ")
        String phoneNumber,

        @NotBlank
        @Size(min = 6, max = 100, message = "Mật khẩu tối thiểu 6 ký tự")
        String password,

        @NotBlank
        @Size(max = 100)
        String displayName) {
}
