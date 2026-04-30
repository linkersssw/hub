package com.yourserver.hub.lobby.provisioning;

import java.util.Objects;

public record ProvisioningResult(String worldName, ProvisioningStatus status, String message) {
    public ProvisioningResult {
        if (worldName == null || worldName.isBlank()) {
            throw new IllegalArgumentException("worldName must not be blank");
        }
        status = Objects.requireNonNull(status, "status");
        message = message == null ? "" : message;
    }

    public static ProvisioningResult planned(String worldName) {
        return new ProvisioningResult(worldName, ProvisioningStatus.PLANNED,
                "World is missing and owned by world loading.");
    }

    public static ProvisioningResult loaded(String worldName, String message) {
        return new ProvisioningResult(worldName, ProvisioningStatus.LOADED, message);
    }

    public static ProvisioningResult failedLoad(String worldName, String message) {
        return new ProvisioningResult(worldName, ProvisioningStatus.FAILED_LOAD, message);
    }
}
