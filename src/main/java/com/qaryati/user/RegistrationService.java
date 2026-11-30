
package com.qaryati.user;

import com.qaryati.shared.DataConflictException;

import java.util.List;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationService {

    private final UserAccountRepository accounts;
    private final RoleRepository roles;
    private final PasswordEncoder encoder;

    public RegistrationService(
            UserAccountRepository accounts,
            RoleRepository roles,
            PasswordEncoder encoder
    ) {
        this.accounts = accounts;
        this.roles = roles;
        this.encoder = encoder;
    }

    @Transactional
    public CurrentUserResponse register(
            RegistrationRequest request
    ) {

        String username = request.username();

        if (accounts.existsByUsername(username)) {
            throw new DataConflictException(
                    "Username is already registered."
            );
        }

        try {

            Role contributor = roles.findByName("CONTRIBUTOR")
                    .orElseGet(() ->
                            roles.saveAndFlush(
                                    new Role("CONTRIBUTOR")
                            )
                    );

            UserAccount account = new UserAccount(
                    username,
                    encoder.encode(request.password()),
                    true,
                    Set.of(contributor)
            );

            accounts.saveAndFlush(account);

        } catch (DataIntegrityViolationException conflict) {

            throw new DataConflictException(
                    "Registration conflicts with existing data."
            );
        }

        return new CurrentUserResponse(
                username,
                List.of("CONTRIBUTOR")
        );
    }
}
