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
 * Refresh token delivery (2026-08-23 security fix, docs/ARCHITECTURE.md §14): every endpoint
 * here that issues a refresh token now ALSO sets it as an httpOnly cookie, on top of still
 * returning it in the JSON body. web-app (2026-08-23 onward) relies purely on the cookie and
 * ignores the body field; mobile-app has no cookie support in its HTTP client and keeps using
 * the JSON body via expo-secure-store, which was never vulnerable to the XSS-via-localStorage
 * risk this fix addresses on web. {@code /refresh} and {@code /logout} accept the refresh token
 * from EITHER source (cookie checked first) so both clients hit the same endpoints.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final String REFRESH_TOKEN_COOKIE = "refreshToken";

    private final AuthService authService;
    private final PasswordResetService passwordResetService;
    private final JwtProperties jwtProperties;

    public AuthController(AuthService authService, PasswordResetService passwordResetService,
                           JwtProperties jwtProperties) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
        this.jwtProperties = jwtProperties;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request,
                                                   HttpServletResponse response) {
        AuthResponse authResponse = authService.register(request);
        setRefreshTokenCookie(response, authResponse.refreshToken());
        return ResponseEntity.status(HttpStatus.CREATED).body(authResponse);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request,
                                                HttpServletResponse response) {
        AuthResponse authResponse = authService.login(request);
        setRefreshTokenCookie(response, authResponse.refreshToken());
        return ResponseEntity.ok(authResponse);
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@RequestBody(required = false) RefreshTokenRequest request,
                                                  @CookieValue(name = REFRESH_TOKEN_COOKIE, required = false) String cookieRefreshToken,
                                                  HttpServletResponse response) {
        AuthResponse authResponse = authService.refresh(resolveRefreshToken(request, cookieRefreshToken));
        setRefreshTokenCookie(response, authResponse.refreshToken());
        return ResponseEntity.ok(authResponse);
    }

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

    @PostMapping("/forgot-password")
    public ResponseEntity<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        passwordResetService.createResetRequest(request.phoneNumber());
        return ResponseEntity.accepted().build();
    }

    private String resolveRefreshToken(RefreshTokenRequest request, String cookieRefreshToken) {
        String token = resolveRefreshTokenOrNull(request, cookieRefreshToken);
        if (token == null) {
            throw new InvalidTokenException("Thiếu refresh token");
        }
        return token;
    }

    private String resolveRefreshTokenOrNull(RefreshTokenRequest request, String cookieRefreshToken) {
        if (cookieRefreshToken != null && !cookieRefreshToken.isBlank()) {
            return cookieRefreshToken;
        }
        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            return request.refreshToken();
        }
        return null;
    }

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
