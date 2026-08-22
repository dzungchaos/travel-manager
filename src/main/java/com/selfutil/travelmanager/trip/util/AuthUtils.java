package com.selfutil.travelmanager.trip.util;

import org.springframework.security.core.Authentication;

public final class AuthUtils {

    private AuthUtils() {
    }

    public static Long currentUserId(Authentication authentication) {
        return Long.valueOf(authentication.getName());
    }
}
