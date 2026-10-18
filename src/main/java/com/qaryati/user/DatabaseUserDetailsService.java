package com.qaryati.user;

import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DatabaseUserDetailsService implements UserDetailsService {
    private final UserAccountRepository accounts;
    public DatabaseUserDetailsService(UserAccountRepository accounts) { this.accounts = accounts; }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) {
        UserAccount account = accounts.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials."));
        // Null status and missing hashes in legacy rows must not grant access.
        if (account.getPasswordHash() == null || account.getPasswordHash().isBlank()) {
            throw new UsernameNotFoundException("Invalid credentials.");
        }
        return User.withUsername(account.getUsername()).password(account.getPasswordHash())
                .disabled(!account.isEnabled())
                .authorities(account.getRoles().stream().map(role -> "ROLE_" + role.getName()).toArray(String[]::new))
                .build();
    }
}
