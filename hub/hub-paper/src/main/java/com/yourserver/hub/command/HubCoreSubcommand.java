package com.yourserver.hub.command;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public enum HubCoreSubcommand {
    INFO("info"),
    DEBUG("debug"),
    LOBBYWORLD("lobbyworld"),
    LOBBY_DEBUG("lobby-debug"),
    RELOAD("reload"),
    STATUS("status");

    private final String literal;

    HubCoreSubcommand(String literal) {
        this.literal = literal;
    }

    public String literal() {
        return literal;
    }

    public static Optional<HubCoreSubcommand> from(String input) {
        String normalized = input.toLowerCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(subcommand -> subcommand.literal.equals(normalized))
                .findFirst();
    }

    public static List<String> literals() {
        return Arrays.stream(values())
                .map(HubCoreSubcommand::literal)
                .toList();
    }
}
