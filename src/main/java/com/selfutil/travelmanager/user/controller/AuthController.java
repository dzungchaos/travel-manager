package com.selfutil.travelmanager.user.controller;

import com.selfutil.travelmanager.user.config.JwtProperties;
import com.selfutil.travelmanager.user.dto.request.ForgotPasswordRequest;
import com.selfutil.travelmanager.user.dto.request.LoginRequest;
import com.selfutil.travelmanager.user.dto.request.RefreshTokenRequest;
import com.selfutil.travelmanager.user.dto.request.RegisterRequest;
import com.selfutil.travelmanager.user.dto.response.AuthResponse;
import com.selfutil.travelmanager.user.exception.InvalidTokenException;
import com.selfutil.travelmanager.user.service.AuthService;
import com.selfutil.travelmanager.user.service.PasswordResetService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/**
 * REST controller (layer: controller) for authentication — register, login, token refresh,
 * logout, and initiating the forgot-password flow. All endpoints here are public
 * ({@code permitAll()} in {@code SecurityConfig}) since none of them can assume a caller already
 * has a valid access token.
 *
 * <p><strong>Refresh token delivery</strong> (2026-08-23 security fix, docs/ARCHITECTURE.md
 * §14): every endpoint here that issues a refresh token now ALSO sets it as an httpOnly cookie,
 * on top of still returning it in the JSON body. web-app (2026-08-23 onward) relies purely on
 * the cookie and ignores the body field; mobile-app has no cookie support in its HTTP client and
 * keeps using the JSON body via expo-secure-store, which was never vulnerable to the
 * XSS-via-localStorage risk this fix addresses on web. {@code /refresh} and {@code /logout}
 * accept the refresh token from EITHER source (cookie checked first) so both clients hit the
 * same endpoints.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    /** Name of the httpOnly cookie carrying the refresh token, scoped to {@code /api/v1/auth}. */
    private static final String REFRESH_TOKEN_COOKIE = "refreshToken";

    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    /** Supplies {@code refreshTokenExpirationDays}, reused as the refresh-token cookie's max age. */
    private final JwtProperties jwtProperties;

    public AuthController(AuthService authService, PasswordResetService passwordResetService,
                           JwtProperties jwtProperties) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
        this.jwtProperties = jwtProperties;
    }

    /**
     * {@code POST /api/v1/auth/register} — create a new account (phone number + password, no
     * OTP/email verification — see docs/CLAUDE.md §6.1) and immediately log the user in.
     *
     * <p>Called when: user submits the registration form on the "Đăng ký" (sign up) screen.
     *
     * @param request  {@code phoneNumber} (must match {@code ^[0-9+][0-9]{7,14}$}, must not
     *                  already be registered), {@code password} (6–100 chars), {@code displayName}
     *                  (max 100 chars)
     * @param response used to also set the {@code refreshToken} httpOnly cookie (see class Javadoc)
     * @return {@code 201} with {@link AuthResponse} ({@code accessToken}, {@code refreshToken})
     * @throws com.selfutil.travelmanager.user.exception.DuplicatePhoneNumberException mapped to
     *         {@code 409} when the phone number is already registered
     */
    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request,
                                                   HttpServletResponse response) {
        AuthResponse authResponse = authService.register(request);
        setRefreshTokenCookie(response, authResponse.refreshToken());
        return ResponseEntity.status(HttpStatus.CREATED).body(authResponse);
    }

    /**
     * {@code POST /api/v1/auth/login} — authenticate with phone number + password.
     *
     * <p>Called when: user submits the "Đăng nhập" (login) form.
     *
     * @param request  {@code phoneNumber}, {@code password}
     * @param response used to also set the {@code refreshToken} httpOnly cookie (see class Javadoc)
     * @return {@code 200} with {@link AuthResponse}
     * @throws com.selfutil.travelmanager.user.exception.InvalidCredentialsException mapped to
     *         {@code 401} when the phone number is unknown or the password doesn't match — the
     *         message is deliberately identical for both cases to avoid revealing which
     *         registered phone numbers exist
     */
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request,
                                                HttpServletResponse response) {
        AuthResponse authResponse = authService.login(request);
        setRefreshTokenCookie(response, authResponse.refreshToken());
        return ResponseEntity.ok(authResponse);
    }

    /**
     * {@code POST /api/v1/auth/refresh} — exchange a valid refresh token for a new access +
     * refresh token pair. The refresh token is single-use (rotation): the one presented is
     * revoked in Redis as part of {@code AuthService.refresh}, and a brand new one is issued —
     * see {@link AuthService#refresh}.
     *
     * <p>Called when: web-app performs a silent refresh on app load or shortly before the access
     * token expires; mobile-app does the same from its stored refresh token. Not a user-initiated
     * action on any particular screen — this runs transparently in the background.
     *
     * @param request             optional JSON body with {@code refreshToken} — the source
     *                            mobile-app uses (no cookie support in its HTTP client)
     * @param cookieRefreshToken  the {@code refreshToken} cookie, if present — the source
     *                            web-app uses; checked first when both are present
     * @param response            used to set the new {@code refreshToken} cookie
     * @return {@code 200} with a new {@link AuthResponse}
     * @throws InvalidTokenException mapped to {@code 401} when neither the cookie nor the body
     *         carries a refresh token, or (thrown by {@code TokenService.resolveUserId} inside
     *         {@code AuthService.refresh}) the token is unknown/expired/already used
     */
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@RequestBody(required = false) RefreshTokenRequest request,
                                                  @CookieValue(name = REFRESH_TOKEN_COOKIE, required = false) String cookieRefreshToken,
                                                  HttpServletResponse response) {
        AuthResponse authResponse = authService.refresh(resolveRefreshToken(request, cookieRefreshToken));
        setRefreshTokenCookie(response, authResponse.refreshToken());
        return ResponseEntity.ok(authResponse);
    }

    /**
     * {@code POST /api/v1/auth/logout} — revoke the current refresh token and clear its cookie.
     * Does not touch the current access token, which remains valid until it naturally expires
     * (stateless JWT trade-off — see the README's "Trạng thái hiện tại" notes).
     *
     * <p>Called when: user taps "Đăng xuất" (logout).
     *
     * @param request             optional JSON body with {@code refreshToken} (mobile-app)
     * @param cookieRefreshToken  the {@code refreshToken} cookie, if present (web-app)
     * @param response            used to clear the {@code refreshToken} cookie unconditionally
     * @return {@code 204} with no body — always succeeds from the client's point of view, even
     *         if no refresh token was present or it was already invalid (best-effort revoke, see
     *         {@link AuthService#logout})
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody(required = false) RefreshTokenRequest request,
                                         @CookieValue(name = REFRESH_TOKEN_COOKIE, required = false) String cookieRefreshToken,
                                         HttpServletResponse response) {
        String refreshToken = resolveRefreshTokenOrNull(request, cookieRefreshToken);
        if (refreshToken != null) {
            authService.logout(refreshToken);
        }
        clearRefreshTokenCookie(response);
        return ResponseEntity.noContent().build();
    }

    /**
     * {@code POST /api/v1/auth/forgot-password} — start the no-OTP forgot-password flow: create
     * a TTL-bound reset request and notify the admin via Telegram (see docs/CLAUDE.md §5 and
     * {@code PasswordResetService.createResetRequest}). Note this endpoint does reveal whether a
     * phone number is registered (404 vs 202) rather than always returning 202 — an intentional
     * trade-off for this family/friends-scale app, see {@code PasswordResetService}'s Javadoc.
     *
     * <p>Called when: user taps "Quên mật khẩu?" (forgot password) on the login screen and
     * submits their phone number.
     *
     * @param request {@code phoneNumber}
     * @return {@code 202} with no body — the request is queued for the admin, not resolved
     *         synchronously
     * @throws com.selfutil.travelmanager.user.exception.UserNotFoundException mapped to
     *         {@code 404} when the phone number isn't registered
     */
    @PostMapping("/forgot-password")
    public ResponseEntity<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        passwordResetService.createResetRequest(request.phoneNumber());
        return ResponseEntity.accepted().build();
    }

    /**
     * Resolves the refresh token to use, cookie first, throwing if neither source has one.
     *
     * @param request            optional JSON body, possibly null or with a blank field
     * @param cookieRefreshToken cookie value, possibly null/blank
     * @return the resolved token, never null
     * @throws InvalidTokenException if neither source carries a usable value
     */
    private String resolveRefreshToken(RefreshTokenRequest request, String cookieRefreshToken) {
        String token = resolveRefreshTokenOrNull(request, cookieRefreshToken);
        if (token == null) {
            throw new InvalidTokenException("Thiếu refresh token");
        }
        return token;
    }

    /**
     * Same resolution as {@link #resolveRefreshToken}, but returns {@code null} instead of
     * throwing — used by {@code /logout}, where a missing token is not an error (see
     * {@link #logout}).
     *
     * @param request            optional JSON body, possibly null or with a blank field
     * @param cookieRefreshToken cookie value, possibly null/blank
     * @return the resolved token, or {@code null} if neither source has one
     */
    private String resolveRefreshTokenOrNull(RefreshTokenRequest request, String cookieRefreshToken) {
        if (cookieRefreshToken != null && !cookieRefreshToken.isBlank()) {
            return cookieRefreshToken;
        }
        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            return request.refreshToken();
        }
        return null;
    }

    /**
     * Sets the {@code refreshToken} httpOnly cookie on the response, scoped to
     * {@code /api/v1/auth} with {@code Secure; SameSite=None} (required for the cross-site
     * Gateway/tunnel setup — see docs/ARCHITECTURE.md §14) and an expiry matching
     * {@code JWT_REFRESH_TOKEN_EXPIRATION_DAYS}.
     *
     * @param response     the response to add the {@code Set-Cookie} header to
     * @param refreshToken the token value to store in the cookie
     */
    private void setRefreshTokenCookie(HttpServletResponse response, String refreshToken) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_TOKEN_COOKIE, refreshToken)
                .httpOnly(true)
                .secure(true)
                .sameSite("None")
                .path("/api/v1/auth")
                .maxAge(Duration.ofDays(jwtProperties.refreshTokenExpirationDays()))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /**
     * Clears the {@code refreshToken} cookie (empty value, zero max age) on logout — same
     * attributes as {@link #setRefreshTokenCookie} so the browser actually matches and removes
     * the existing cookie rather than setting an unrelated one.
     *
     * @param response the response to add the clearing {@code Set-Cookie} header to
     */
    private void clearRefreshTokenCookie(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_TOKEN_COOKIE, "")
                .httpOnly(true)
                .secure(true)
                .sameSite("None")
                .path("/api/v1/auth")
                .maxAge(Duration.ZERO)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
