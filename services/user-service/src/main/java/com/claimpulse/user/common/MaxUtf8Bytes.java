package com.claimpulse.user.common;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.charset.StandardCharsets;

/** Limits a string's length in UTF-8 BYTES. @Size counts characters, which isn't the same. */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Constraint(validatedBy = MaxUtf8Bytes.Validator.class)
public @interface MaxUtf8Bytes {

    int value();

    /** {value} is replaced with the number above. */
    String message() default "must be at most {value} bytes long";

    // Every constraint annotation must declare these two. We don't use them.
    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<MaxUtf8Bytes, String> {

        private int max;

        @Override
        public void initialize(MaxUtf8Bytes annotation) {
            this.max = annotation.value();
        }

        @Override
        public boolean isValid(String text, ConstraintValidatorContext context) {
            // null is valid by convention: "required" is @NotBlank's job, not ours
            return text == null || text.getBytes(StandardCharsets.UTF_8).length <= max;
        }
    }
}
