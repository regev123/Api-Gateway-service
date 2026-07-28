package com.generic.gateway.validation;

import java.util.List;

/**
 * Minimal CORS credentials/origin view used by shared validation helpers.
 * Consuming apps adapt their configuration types to this interface.
 */
public interface CorsOriginPolicy {

    boolean isAllowCredentials();

    List<String> getAllowedOrigins();
}
