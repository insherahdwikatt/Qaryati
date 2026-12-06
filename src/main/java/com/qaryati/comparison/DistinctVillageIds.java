package com.qaryati.comparison;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = DistinctVillageIds.Validator.class)
public @interface DistinctVillageIds {

    String message() default "Village IDs must be distinct.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<DistinctVillageIds, List<Long>> {
        @Override
        public boolean isValid(List<Long> value, ConstraintValidatorContext context) {
            if (value == null) {
                return true;
            }
            Set<Long> seen = new HashSet<>();
            for (Long id : value) {
                if (id != null && !seen.add(id)) {
                    return false;
                }
            }
            return true;
        }
    }
}
