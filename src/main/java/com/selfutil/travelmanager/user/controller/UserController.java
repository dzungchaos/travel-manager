package com.selfutil.travelmanager.user.controller;

import com.selfutil.travelmanager.user.dto.request.ChangePasswordRequest;
import com.selfutil.travelmanager.user.dto.request.UpdateProfileRequest;
import com.selfutil.travelmanager.user.dto.response.UserProfileResponse;
import com.selfutil.travelmanager.user.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users/me")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public ResponseEntity<UserProfileResponse> getProfile(Authentication authentication) {
        return ResponseEntity.ok(userService.getProfile(currentUserId(authentication)));
    }

    @PutMapping
    public ResponseEntity<UserProfileResponse> updateProfile(Authentication authentication,
                                                               @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(userService.updateProfile(currentUserId(authentication), request));
    }

    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(Authentication authentication,
                                                @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(currentUserId(authentication), request);
        return ResponseEntity.noContent().build();
    }

    static Long currentUserId(Authentication authentication) {
        return Long.valueOf(authentication.getName());
    }
}
