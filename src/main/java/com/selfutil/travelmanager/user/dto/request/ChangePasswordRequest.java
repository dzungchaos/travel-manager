package com.selfutil.travelmanager.user.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank String oldPassword,
        @NotBlank @Size(min = 6, max = 100, message = "Mật khẩu tối thiểu 6 ký tự") String newPassword) {
}
