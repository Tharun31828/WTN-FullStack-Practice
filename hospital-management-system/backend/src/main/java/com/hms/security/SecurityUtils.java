package com.hms.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityUtils {
    private SecurityUtils() {}

    public static UserPrincipal currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal) {
            return principal;
        }
        throw new IllegalStateException("No authenticated user in context");
    }

    public static String currentUserId() {
        return currentUser().getId();
    }

    public static boolean hasAnyRole(String... roles) {
        UserPrincipal p = currentUser();
        for (String role : roles) {
            if (p.hasRole(role)) return true;
        }
        return false;
    }
}
