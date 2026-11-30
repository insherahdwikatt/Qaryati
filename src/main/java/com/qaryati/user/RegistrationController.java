
package com.qaryati.user;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.qaryati.shared.DataConflictException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class RegistrationController {

    private final UserAccountRepository accounts;
    private final RoleRepository roles;
    private final PasswordEncoder encoder;

    public RegistrationController(
            UserAccountRepository accounts,
            RoleRepository roles,
            PasswordEncoder encoder
    ) {
        this.accounts = accounts;
        this.roles = roles;
        this.encoder = encoder;
    }

    public record RegistrationRequest(

            @NotBlank
            @Size(min = 3, max = 50)
            @Pattern(regexp = "[a-zA-Z0-9_.-]+")
            String username,

            @NotBlank
            @Size(min = 8, max = 72)
            String password

    ) {
        @AssertTrue
        public boolean isPasswordSupported() {
            return PasswordInput.isSupported(password);
        }

        @JsonAnySetter
        public void rejectUnknownField(String field, Object value) {
            throw new IllegalArgumentException(
                    "Unsupported registration field."
            );
        }

        @Override
        public String toString() {
            return "RegistrationRequest[credentials hidden]";
        }
    }

    @PostMapping(
            value = "/register",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    @Transactional
    public ResponseEntity<CurrentUserResponse> register(
            @Valid @RequestBody RegistrationRequest request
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

        CurrentUserResponse response =
                new CurrentUserResponse(
                        username,
                        List.of("CONTRIBUTOR")
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .header("Cache-Control", "no-store")
                .body(response);
    }
}
