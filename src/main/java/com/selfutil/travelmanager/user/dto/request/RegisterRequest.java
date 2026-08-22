package com.selfutil.travelmanager.user.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank
        @Pattern(regexp = "^[0-9+][0-9]{7,14}$", message = "Số điện thoại không hợp lệ")
        String phoneNumber,

        @NotBlank
        @Size(min = 6, max = 100, message = "Mật khẩu tối thiểu 6 ký tự")
        String password,

        @NotBlank
        @Size(max = 100)
        String displayName) {
}
