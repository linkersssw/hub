package com.yourserver.hub.lobby;

import org.bukkit.World;

/**
 * Immutable lobby world snapshot captured during registry refresh.
 *
 * <p>{@code world} is intentionally nullable for missing, unloaded, disabled, and failed candidates.</p>
 */
public record LobbyWorldCandidate(
        String name,
        World world,
        LobbyWorldState state,
        boolean acceptingNewPlayers,
        int capacity,
        int softCapacity,
        String spawnId,
        int currentPlayers
) {
}
