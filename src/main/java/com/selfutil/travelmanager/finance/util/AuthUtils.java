package com.selfutil.travelmanager.finance.util;

import org.springframework.security.core.Authentication;

/** Single place that knows the JWT subject is the user id, so controllers never parse it inline. */
public final class AuthUtils {

    private AuthUtils() {
    }

    public static Long currentUserId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            throw new IllegalStateException("Không xác định được người dùng từ token");
        }
        return Long.valueOf(authentication.getName());
    }
}
