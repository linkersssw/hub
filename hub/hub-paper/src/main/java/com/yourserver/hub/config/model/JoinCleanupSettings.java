package com.yourserver.hub.config.model;

public record JoinCleanupSettings(
        boolean clearCursor,
        boolean resetExp,
        boolean clearPotionEffects
) {
}
