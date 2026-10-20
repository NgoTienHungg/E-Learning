package com.elearning.course.security;

import org.springframework.security.oauth2.jwt.Jwt;

public final class AuthenticatedUserId {

    private AuthenticatedUserId() {
    }

    public static String from(Jwt jwt) {
        if (jwt == null) {
            return null;
        }
        String userId = jwt.getClaimAsString("userId");
        if (userId != null && !userId.isBlank()) {
            return userId;
        }
        return jwt.getSubject();
    }
}
