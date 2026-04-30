package com.yourserver.hub.config.model;

public record SpawnSettings(
        boolean teleportOnJoin,
        boolean teleportOnRespawn,
        boolean voidRescue
) {
}
