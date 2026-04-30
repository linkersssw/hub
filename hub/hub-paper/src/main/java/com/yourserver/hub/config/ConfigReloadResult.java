package com.yourserver.hub.config;

import com.yourserver.hub.config.model.RuntimeConfig;

import java.util.List;
import java.util.Optional;

public record ConfigReloadResult(
        ReloadStatus status,
        Optional<RuntimeConfig> runtimeConfig,
        List<ConfigValidationError> errors,
        long durationMs
) {
    public ConfigReloadResult {
        runtimeConfig = runtimeConfig == null ? Optional.empty() : runtimeConfig;
        errors = List.copyOf(errors);
    }

    public static ConfigReloadResult success(RuntimeConfig runtimeConfig, long durationMs) {
        return new ConfigReloadResult(ReloadStatus.SUCCESS, Optional.of(runtimeConfig), List.of(), durationMs);
    }

    public static ConfigReloadResult failed(List<ConfigValidationError> errors, long durationMs) {
        return new ConfigReloadResult(ReloadStatus.FAILED, Optional.empty(), errors, durationMs);
    }

    public boolean success() {
        return status == ReloadStatus.SUCCESS;
    }
}
