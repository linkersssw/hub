package com.yourserver.hub.config.model;

public record ProxySettings(
        ProxyMode mode,
        String channel,
        int requestTimeoutMs,
        int connectCooldownMs,
        ProxyFallbackSettings fallback
) {
}
