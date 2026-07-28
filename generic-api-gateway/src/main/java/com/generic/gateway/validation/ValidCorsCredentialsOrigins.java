package com.generic.gateway.validation;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

/**
 * Rejects {@code allow-credentials=true} when {@code allowed-origins} contains {@code *}.
 * Annotate a type that implements {@link com.generic.gateway.validation.CorsOriginPolicy}.
 */
@Documented
@Constraint(validatedBy = CorsCredentialsOriginsValidator.class)
@Target(TYPE)
@Retention(RUNTIME)
public @interface ValidCorsCredentialsOrigins {

    String message() default "allowed-origins must contain explicit origins when allow-credentials is true; "
            + "wildcard origin '*' is not allowed";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
