package com.qaryati.user;

import java.util.List;
import org.springframework.security.core.Authentication;

public record CurrentUserResponse(String username, List<String> roles) {
    public static CurrentUserResponse from(Authentication authentication) {
        return new CurrentUserResponse(authentication.getName(), authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> authority.substring(5)).sorted().toList());
    }
}
