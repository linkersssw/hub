package com.yourserver.hub.lobby;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.concurrent.CompletableFuture;

final class AsyncPlayerTeleporter implements PlayerTeleporter {
    @Override
    public CompletableFuture<Boolean> teleport(Player player, Location location) {
        return player.teleportAsync(location);
    }
}
