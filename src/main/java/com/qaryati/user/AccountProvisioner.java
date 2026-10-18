package com.qaryati.user;

import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountProvisioner {
    private static final Set<String> DOCUMENTED_ROLES = Set.of("CONTRIBUTOR", "VERIFIER", "ADMINISTRATOR");
    private final UserAccountRepository accounts;
    private final RoleRepository roles;
    private final PasswordEncoder encoder;

    public AccountProvisioner(UserAccountRepository accounts, RoleRepository roles, PasswordEncoder encoder) {
        this.accounts = accounts;
        this.roles = roles;
        this.encoder = encoder;
    }

    @Transactional
    public void provision(String username, String password, String roleName) {
        if (username == null || username.isBlank() || !PasswordInput.isSupported(password)
                || roleName == null || !DOCUMENTED_ROLES.contains(roleName)) {
            throw new IllegalStateException("Invalid account provisioning configuration.");
        }
        String normalizedUsername = username.trim(); // Matches Spring form login's username normalization.
        if (accounts.existsByUsername(normalizedUsername)) return;
        try {
            Role role = roles.findByName(roleName).orElseGet(() -> roles.saveAndFlush(new Role(roleName)));
            accounts.saveAndFlush(new UserAccount(normalizedUsername, encoder.encode(password), true, Set.of(role)));
        } catch (DataIntegrityViolationException conflict) {
            // No exception cause: SQL error details can contain the account's encoded credential.
            throw new IllegalStateException("Account provisioning conflicted with existing data; retry startup.");
        }
    }
}
