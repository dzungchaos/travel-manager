package com.selfutil.travelmanager.gateway.filter;

import org.springframework.stereotype.Component;

/**
 * Routes that pass through without a JWT check (gateway-service/CLAUDE.md §1/§5):
 * - /api/v1/auth/**  — register/login/forgot-password/refresh are inherently pre-login.
 * - /api/v1/admin/**  — the gateway must NOT apply JWT here; user-service alone gatekeeps
 *   these via the X-Admin-Key header, so the gateway just forwards them untouched.
 * - /actuator/health — operational endpoint, not part of the business API.
 */
@Component
public class PublicRouteMatcher {

    public boolean isPublic(String path) {
        return path.startsWith("/api/v1/auth/")
                || path.startsWith("/api/v1/admin/")
                || path.startsWith("/actuator/health");
    }
}
