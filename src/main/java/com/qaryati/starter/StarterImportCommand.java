package com.qaryati.starter;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import com.qaryati.user.PasswordInput;

/** Credentialed local command adapter. The same DAO/UserDetailsService/encoder as web login. */
@Component
public class StarterImportCommand {
    private final DaoAuthenticationProvider provider;
    private final StarterDatasetLoader loader;
    private final StarterImportService service;
    public StarterImportCommand(UserDetailsService users, PasswordEncoder encoder, StarterDatasetLoader loader, StarterImportService service) {
        provider = new DaoAuthenticationProvider(users); provider.setPasswordEncoder(encoder);
        this.loader = loader; this.service = service;
    }
    public StarterImportService.Result execute(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty())
            throw new StarterImportException("Set QARYATI_STARTER_USERNAME and QARYATI_STARTER_PASSWORD for an existing administrator.");
        if (!PasswordInput.isSupported(password)) throw new StarterImportException("Starter password must satisfy the existing 1..72 UTF-8-byte login rule.");
        var previous = SecurityContextHolder.getContext();
        try {
            var authentication = provider.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(username.trim(), password));
            if (authentication.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals("ROLE_ADMINISTRATOR")))
                throw new StarterImportException("Starter import requires an existing enabled ADMINISTRATOR account; no roles were changed.");
            if (authentication instanceof org.springframework.security.core.CredentialsContainer credentials) credentials.eraseCredentials();
            var context = SecurityContextHolder.createEmptyContext(); context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            return service.importDataset(loader.load());
        } catch (AuthenticationException invalid) {
            throw new StarterImportException("Starter authentication failed; use an existing enabled administrator with valid credentials.");
        } finally { SecurityContextHolder.setContext(previous); }
    }
}
