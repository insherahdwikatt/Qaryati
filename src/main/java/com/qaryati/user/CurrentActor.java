package com.qaryati.user;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class CurrentActor {
    public record Actor(Long id, String username) {}
    public Actor requireActor() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AccountPrincipal principal)
                || principal.getAccountId() == null) {
            // No fallback to a request user ID or a username lookup that could identify a recreated account.
            throw new IllegalStateException("A persisted authenticated actor is required.");
        }
        return new Actor(principal.getAccountId(), principal.getUsername());
    }
}
