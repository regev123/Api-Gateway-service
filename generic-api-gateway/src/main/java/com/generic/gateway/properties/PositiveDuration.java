package com.generic.gateway.properties;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

@Documented
@Constraint(validatedBy = PositiveDurationValidator.class)
@Target(FIELD)
@Retention(RUNTIME)
public @interface PositiveDuration {

    String message() default "must be a positive duration";

    long maxMillis() default Long.MAX_VALUE;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
