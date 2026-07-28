package com.generic.gateway.properties;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.Duration;

/**
 * Ensures a {@link Duration} is non-null, strictly positive, and within an optional millisecond ceiling.
 */
public class PositiveDurationValidator implements ConstraintValidator<PositiveDuration, Duration> {

    private long maxMillis;

    @Override
    public void initialize(PositiveDuration constraintAnnotation) {
        maxMillis = constraintAnnotation.maxMillis();
    }

    @Override
    public boolean isValid(Duration value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        if (value.isZero() || value.isNegative()) {
            return false;
        }
        return value.toMillis() <= maxMillis;
    }
}
