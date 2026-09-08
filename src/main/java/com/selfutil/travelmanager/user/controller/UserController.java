package com.selfutil.travelmanager.user.controller;

import com.selfutil.travelmanager.user.dto.request.ChangePasswordRequest;
import com.selfutil.travelmanager.user.dto.request.UpdateProfileRequest;
import com.selfutil.travelmanager.user.dto.response.UserProfileResponse;
import com.selfutil.travelmanager.user.security.AuthenticatedUserId;
import com.selfutil.travelmanager.user.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller (layer: controller) for the caller's own profile — everything under
 * {@code /api/v1/users/me}. Requires JWT (see {@code SecurityConfig}); the caller's id is read
 * from the token via {@link AuthenticatedUserId}, never from a path/query parameter, so a user
 * can only ever act on their own account through this controller.
 *
 * <p>For viewing/searching <em>other</em> users' public profiles, see
 * {@link PublicUserController} instead.
 */
@RestController
@RequestMapping("/api/v1/users/me")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * {@code GET /api/v1/users/me} — the caller's own profile.
     *
     * <p>Called when: web-app/mobile-app load the "Hồ sơ cá nhân" (profile) screen, and also on
     * app start to hydrate the logged-in user's display name/avatar for the header/drawer.
     *
     * @param authentication injected by Spring Security from the validated access token
     * @return {@code 200} with {@link UserProfileResponse} ({@code id}, {@code phoneNumber},
     *         {@code displayName}, {@code avatarUrl}, {@code createdAt})
     */
    @GetMapping
    public ResponseEntity<UserProfileResponse> getProfile(Authentication authentication) {
        return ResponseEntity.ok(userService.getProfile(AuthenticatedUserId.resolve(authentication)));
    }

    /**
     * {@code PUT /api/v1/users/me} — update the caller's display name and/or avatar URL.
     *
     * <p>Called when: user edits and saves the profile screen (display name required, avatar
     * URL optional — this app does not host image uploads, only stores a URL).
     *
     * @param authentication injected by Spring Security from the validated access token
     * @param request        {@code displayName} (required, max 100 chars), {@code avatarUrl}
     *                        (optional, max 500 chars)
     * @return {@code 200} with the updated {@link UserProfileResponse}
     * @throws jakarta.validation.ConstraintViolationException mapped by
     *         {@code GlobalExceptionHandler} to {@code 400} when {@code displayName} is blank or
     *         either field exceeds its max length
     */
    @PutMapping
    public ResponseEntity<UserProfileResponse> updateProfile(Authentication authentication,
                                                               @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(userService.updateProfile(AuthenticatedUserId.resolve(authentication), request));
    }

    /**
     * {@code PUT /api/v1/users/me/password} — change the caller's password while logged in
     * (distinct from the forgot-password flow, which does not require the old password).
     *
     * <p>Called when: user submits the "Đổi mật khẩu" (change password) form from the profile
     * screen, providing both their current and new password.
     *
     * @param authentication injected by Spring Security from the validated access token
     * @param request        {@code oldPassword} (must match the stored hash) and
     *                        {@code newPassword} (6–100 chars)
     * @return {@code 204} with no body on success
     * @throws com.selfutil.travelmanager.user.exception.InvalidCredentialsException mapped to
     *         {@code 401} when {@code oldPassword} does not match
     */
    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(Authentication authentication,
                                                @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(AuthenticatedUserId.resolve(authentication), request);
        return ResponseEntity.noContent().build();
    }
}
