package com.qaryati.source;

import jakarta.validation.*;
import java.lang.annotation.*;
import java.net.URI;

@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = HttpSourceUrl.Validator.class)
public @interface HttpSourceUrl {
    String message() default "Must be an absolute HTTP or HTTPS metadata URL without user credentials.";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<HttpSourceUrl, String> {
        public boolean isValid(String value, ConstraintValidatorContext context) {
            if (value == null) return true;
            try {
                URI uri = new URI(value);
                return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                        && uri.getHost() != null && uri.getRawUserInfo() == null
                        && uri.getPort() >= -1 && uri.getPort() <= 65535;
            } catch (Exception invalid) { return false; }
        }
    }
}
