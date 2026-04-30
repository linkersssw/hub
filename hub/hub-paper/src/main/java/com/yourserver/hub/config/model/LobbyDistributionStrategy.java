package com.yourserver.hub.config.model;

import java.util.Locale;
import java.util.Optional;

public enum LobbyDistributionStrategy {
    LEAST_PLAYERS,
    ROUND_ROBIN,
    RANDOM;

    public static Optional<LobbyDistributionStrategy> fromConfigValue(String value) {
        if (value == null) {
            return Optional.empty();
        }

        String normalized = value.trim().replace('-', '_').toUpperCase(Locale.ROOT);
        try {
            return Optional.of(LobbyDistributionStrategy.valueOf(normalized));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}
