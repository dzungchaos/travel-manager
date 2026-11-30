package com.selfutil.travelmanager.user.dto.request;

import jakarta.validation.constraints.NotBlank;

/**
 * Request body (layer: dto) for {@code POST /api/v1/auth/login}. Not pattern/size-validated
 * beyond non-blank (unlike {@link RegisterRequest}) — an invalid format simply won't match any
 * stored phone number, so {@code AuthService.login} naturally rejects it with the same generic
 * {@code InvalidCredentialsException} as a wrong password, with no need for a separate format
 * check.
 *
 * @param phoneNumber the account's phone number
 * @param password    the account's plain-text password, compared against the stored BCrypt hash
 */
public record LoginRequest(
        @NotBlank String phoneNumber,
        @NotBlank String password) {
}
