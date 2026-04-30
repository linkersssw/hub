package com.yourserver.hub.config.model;

public record ProxyFallbackSettings(
        boolean enabled,
        ProxyFallbackMode mode,
        String channel
) {
}
