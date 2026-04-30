package com.yourserver.hub.config.model;

public record ServerStatusSettings(
        boolean enabled,
        String channel,
        int updateIntervalSeconds,
        int requestTimeoutMs,
        int staleAfterSeconds,
        int maxServersPerRequest,
        boolean showInMenu,
        ClickSettings click
) {
    public record ClickSettings(
            boolean blockOffline,
            boolean blockNotRegistered,
            UnknownPolicy unknownPolicy
    ) {
    }

    public enum UnknownPolicy {
        ALLOW,
        BLOCK
    }
}
