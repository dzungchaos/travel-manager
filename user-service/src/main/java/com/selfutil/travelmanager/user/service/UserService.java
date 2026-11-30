package com.selfutil.travelmanager.user.service;

import com.selfutil.travelmanager.user.dto.request.ChangePasswordRequest;
import com.selfutil.travelmanager.user.dto.request.UpdateProfileRequest;
import com.selfutil.travelmanager.user.dto.response.PublicUserResponse;
import com.selfutil.travelmanager.user.dto.response.UserProfileResponse;
import com.selfutil.travelmanager.user.entity.User;
import com.selfutil.travelmanager.user.exception.InvalidCredentialsException;
import com.selfutil.travelmanager.user.exception.UserNotFoundException;
import com.selfutil.travelmanager.user.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business-logic service (layer: service) for profile viewing/editing and password change.
 * Backs {@link com.selfutil.travelmanager.user.controller.UserController} (the caller's own
 * profile) and {@link com.selfutil.travelmanager.user.controller.PublicUserController} (looking
 * up other users).
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder, TokenService tokenService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    /**
     * Loads the caller's own full profile, including phone number. Called by
     * {@code UserController.getProfile} on {@code GET /api/v1/users/me}.
     *
     * @param userId the caller's id (from the JWT, via {@code AuthenticatedUserId})
     * @return the full {@link UserProfileResponse}
     * @throws UserNotFoundException if no user has this id (should not normally happen for a
     *                                 caller with a valid token, but the account could in theory
     *                                 have been removed directly via DB since the token was
     *                                 issued)
     */
    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(Long userId) {
        return toResponse(findUser(userId));
    }

    /**
     * Loads another user's public profile (no phone number). Called by
     * {@code PublicUserController.getPublicProfile} on {@code GET /api/v1/users/{id}}.
     *
     * @param userId the target user's id
     * @return the {@link PublicUserResponse}
     * @throws UserNotFoundException if no user has this id
     */
    @Transactional(readOnly = true)
    public PublicUserResponse getPublicProfile(Long userId) {
        User user = findUser(userId);
        return new PublicUserResponse(user.getId(), user.getDisplayName(), user.getAvatarUrl());
    }

    /**
     * Looks up a user's public profile by exact phone number. Called by
     * {@code PublicUserController.searchByPhone} on {@code GET /api/v1/users/search?phone=} —
     * used by the "search by phone number to send a friend request" flow (find first, confirm
     * the display name, then call {@code POST /api/v1/friends/requests}).
     *
     * @param phoneNumber exact phone number to match
     * @return the {@link PublicUserResponse}
     * @throws UserNotFoundException if no user has this phone number
     */
    @Transactional(readOnly = true)
    public PublicUserResponse getPublicProfileByPhone(String phoneNumber) {
        User user = userRepository.findByPhoneNumber(phoneNumber)
                .orElseThrow(() -> new UserNotFoundException("Không tìm thấy người dùng với số điện thoại này"));
        return new PublicUserResponse(user.getId(), user.getDisplayName(), user.getAvatarUrl());
    }

    /**
     * Overwrites the caller's display name and avatar URL. Called by
     * {@code UserController.updateProfile} on {@code PUT /api/v1/users/me}.
     *
     * @param userId  the caller's id
     * @param request new {@code displayName} (required) and {@code avatarUrl} (optional,
     *                 {@code null} clears it)
     * @return the updated {@link UserProfileResponse}
     * @throws UserNotFoundException if no user has this id
     */
    @Transactional
    public UserProfileResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = findUser(userId);
        user.setDisplayName(request.displayName());
        user.setAvatarUrl(request.avatarUrl());
        return toResponse(userRepository.save(user));
    }

    /**
     * Changes the caller's password while logged in. Called by
     * {@code UserController.changePassword} on {@code PUT /api/v1/users/me/password}.
     *
     * <p>Algorithm: verify {@code oldPassword} against the stored BCrypt hash, hash and persist
     * {@code newPassword}, then revoke every active refresh token for this user
     * ({@link TokenService#revokeAllForUser}) so any other logged-in session (device/browser)
     * cannot silently keep refreshing with credentials from before the change — it must log in
     * again with the new password. The caller's own current access token is not revoked (cannot
     * be, statelessly) and remains valid until it naturally expires.
     *
     * @param userId  the caller's id
     * @param request {@code oldPassword} (must match) and {@code newPassword} (6–100 chars)
     * @throws UserNotFoundException        if no user has this id
     * @throws InvalidCredentialsException if {@code oldPassword} doesn't match the stored hash
     */
    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = findUser(userId);
        if (!passwordEncoder.matches(request.oldPassword(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Mật khẩu cũ không đúng");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        tokenService.revokeAllForUser(userId);
    }

    /**
     * @param userId the id to look up
     * @return the matching {@link User} entity
     * @throws UserNotFoundException if no user has this id
     */
    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("Không tìm thấy người dùng"));
    }

    /**
     * @param user the entity to convert
     * @return the equivalent {@link UserProfileResponse}
     */
    private UserProfileResponse toResponse(User user) {
        return new UserProfileResponse(
                user.getId(), user.getPhoneNumber(), user.getDisplayName(),
                user.getAvatarUrl(), user.getCreatedAt());
    }
}
