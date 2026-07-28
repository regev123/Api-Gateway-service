package com.generic.gateway.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.List;

/**
 * Validates configured header-name lists do not contain null or blank entries.
 */
public class NonBlankHeaderElementsValidator
        implements ConstraintValidator<NonBlankHeaderElements, List<String>> {

    @Override
    public boolean isValid(List<String> value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        for (String header : value) {
            if (header == null || header.isBlank()) {
                return false;
            }
        }
        return true;
    }
}
