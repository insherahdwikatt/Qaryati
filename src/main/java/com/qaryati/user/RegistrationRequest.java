
package com.qaryati.user;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.*;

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
