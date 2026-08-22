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
 * Admin-only endpoints, gated by {@code X-Admin-Key} (see AdminKeyAuthFilter), not JWT.
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final PasswordResetService passwordResetService;

    public AdminController(PasswordResetService passwordResetService) {
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/reset-password")
    public ResponseEntity<AdminResetPasswordResponse> resetPassword(@RequestBody AdminResetPasswordRequest request) {
        return ResponseEntity.ok(passwordResetService.resetPassword(request.phoneNumber(), request.requestId()));
    }
}
