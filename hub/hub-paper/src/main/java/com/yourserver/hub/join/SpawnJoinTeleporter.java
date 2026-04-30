package com.yourserver.hub.join;

import com.yourserver.hub.spawn.SpawnTeleportReason;
import org.bukkit.entity.Player;

import java.util.concurrent.CompletableFuture;

@FunctionalInterface
interface SpawnJoinTeleporter {
    CompletableFuture<Boolean> teleportToSpawn(Player player, SpawnTeleportReason reason);
}
