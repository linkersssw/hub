package com.yourserver.hub.config.model;

public record SpawnLocation(
        String world,
        double x,
        double y,
        double z,
        float yaw,
        float pitch
) {
}
