package com.generic.gateway.properties;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.util.unit.DataSize;

/**
 * Ensures Netty decoder sizes are positive and fit in {@link Integer#MAX_VALUE}.
 */
public class NettyDecoderSizeValidator implements ConstraintValidator<NettyDecoderSize, DataSize> {

    @Override
    public boolean isValid(DataSize value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        long bytes = value.toBytes();
        return bytes > 0 && bytes <= Integer.MAX_VALUE;
    }
}
