package com.yourserver.hub.config.model;

public record CommandSettings(
        String hubcorePermission,
        String hubPermission,
        String hubModeLobbyTargetServer,
        String setHubPermission
) {
}
