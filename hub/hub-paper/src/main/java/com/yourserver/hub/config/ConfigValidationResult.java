package com.yourserver.hub.config;

import java.util.List;

public record ConfigValidationResult(List<ConfigValidationError> errors) {
    public ConfigValidationResult {
        errors = List.copyOf(errors);
    }

    public boolean valid() {
        return errors.isEmpty();
    }
}
