package com.tomato.live.common;

import com.tomato.live.user.Role;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

public final class CurrentActor {
    private CurrentActor() { }

    public static UUID id() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getPrincipal() == null || "anonymousUser".equals(auth.getPrincipal())) {
            throw ApiException.unauthorized("Authentication is required");
        }
        return UUID.fromString(auth.getName());
    }

    public static boolean hasRole(Role role) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + role.name()));
    }

    public static void requireRole(Role role) {
        if (!hasRole(role) && !hasRole(Role.ADMIN)) throw ApiException.forbidden("Required role: " + role.name());
    }

    public static void requireOwnerOrAdmin(UUID ownerId) {
        if (!id().equals(ownerId) && !hasRole(Role.ADMIN)) throw ApiException.forbidden("You can only access your own resource");
    }
}
