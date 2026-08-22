package com.selfutil.travelmanager.user.dto.request;

import jakarta.validation.constraints.NotBlank;

public record ForgotPasswordRequest(@NotBlank String phoneNumber) {
}
