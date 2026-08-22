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

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(Long userId) {
        return toResponse(findUser(userId));
    }

    @Transactional(readOnly = true)
    public PublicUserResponse getPublicProfile(Long userId) {
        User user = findUser(userId);
        return new PublicUserResponse(user.getId(), user.getDisplayName(), user.getAvatarUrl());
    }

    /** Used by the "search by phone number to send a friend request" flow. */
    @Transactional(readOnly = true)
    public PublicUserResponse getPublicProfileByPhone(String phoneNumber) {
        User user = userRepository.findByPhoneNumber(phoneNumber)
                .orElseThrow(() -> new UserNotFoundException("Không tìm thấy người dùng với số điện thoại này"));
        return new PublicUserResponse(user.getId(), user.getDisplayName(), user.getAvatarUrl());
    }

    @Transactional
    public UserProfileResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = findUser(userId);
        user.setDisplayName(request.displayName());
        user.setAvatarUrl(request.avatarUrl());
        return toResponse(userRepository.save(user));
    }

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

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("Không tìm thấy người dùng"));
    }

    private UserProfileResponse toResponse(User user) {
        return new UserProfileResponse(
                user.getId(), user.getPhoneNumber(), user.getDisplayName(),
                user.getAvatarUrl(), user.getCreatedAt());
    }
}
