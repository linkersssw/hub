package com.yourserver.hub.lobby;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.concurrent.CompletableFuture;

interface PlayerTeleporter {
    CompletableFuture<Boolean> teleport(Player player, Location location);
}
