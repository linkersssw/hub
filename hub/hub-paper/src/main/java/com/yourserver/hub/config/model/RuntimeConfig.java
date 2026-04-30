package com.yourserver.hub.config.model;

public record RuntimeConfig(
        ConfigMetadata metadata,
        ServerSettings server,
        LobbyDistributionSettings lobbyDistribution,
        CommandSettings commands,
        DebugSettings debug,
        WorldSettings worlds,
        SpawnSettings spawn,
        JoinSettings join,
        ProxySettings proxy,
        ServerStatusSettings serverStatus,
        ProtectionSettings protection,
        VisibilitySettings visibility,
        PlaceholderSettings placeholders,
        HotbarSettings hotbar,
        MenuDiscovery menus,
        MessageRegistry messages,
        SpawnData spawnData
) {
}
