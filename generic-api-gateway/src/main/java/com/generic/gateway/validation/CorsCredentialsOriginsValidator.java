package com.generic.gateway.validation;

import com.generic.gateway.validation.CorsCredentialsPolicy;
import com.generic.gateway.validation.CorsOriginPolicy;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Bean Validation adapter for {@link CorsCredentialsPolicy}.
 */
public class CorsCredentialsOriginsValidator
        implements ConstraintValidator<ValidCorsCredentialsOrigins, CorsOriginPolicy> {

    @Override
    public boolean isValid(CorsOriginPolicy policy, ConstraintValidatorContext context) {
        return !CorsCredentialsPolicy.allowsWildcardOriginWithCredentials(policy);
    }
}
