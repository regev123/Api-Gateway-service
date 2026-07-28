package com.generic.gateway.properties;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

/**
 * Validates a {@link org.springframework.util.unit.DataSize} for Netty decoder limits.
 */
@Documented
@Constraint(validatedBy = NettyDecoderSizeValidator.class)
@Target(FIELD)
@Retention(RUNTIME)
public @interface NettyDecoderSize {

    String message() default "must be a positive size that fits in a 32-bit integer";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
