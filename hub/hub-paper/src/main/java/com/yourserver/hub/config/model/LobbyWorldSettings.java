package com.yourserver.hub.config.model;

public record LobbyWorldSettings(
        String name,
        boolean enabled,
        boolean acceptingNewPlayers,
        int capacity,
        int softCapacity,
        String spawnId
) {
}
