package com.yourserver.hub.config.model;

import java.util.List;

public record LobbyDistributionSettings(
        boolean enabled,
        String modeId,
        LobbyDistributionStrategy strategy,
        boolean autoLoadWorldsOnStart,
        boolean preloadSpawnChunksOnStart,
        int preloadRadiusChunks,
        String defaultWorld,
        List<LobbyWorldSettings> worlds
) {
    public LobbyDistributionSettings {
        worlds = List.copyOf(worlds);
    }
}
