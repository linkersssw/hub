package com.yourserver.hub.config.model;

import java.util.Locale;
import java.util.Optional;

public enum ServerRole {
    MAIN_HUB,
    MODE_LOBBY;

    public static Optional<ServerRole> fromConfigValue(String value) {
        if (value == null) {
            return Optional.empty();
        }

        String normalized = value.trim().replace('-', '_').toUpperCase(Locale.ROOT);
        try {
            return Optional.of(ServerRole.valueOf(normalized));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}
