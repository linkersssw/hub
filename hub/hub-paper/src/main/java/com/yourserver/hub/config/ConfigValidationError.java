package com.yourserver.hub.config;

public record ConfigValidationError(
        String file,
        String path,
        ConfigValidationCode code,
        String message
) {
}
