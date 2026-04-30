package com.yourserver.hub.lobby;

import com.yourserver.hub.spawn.SpawnService;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.Objects;

final class SpawnServiceLobbySpawnResolver implements LobbySpawnResolver {
    private final SpawnService spawnService;

    SpawnServiceLobbySpawnResolver(SpawnService spawnService) {
        this.spawnService = Objects.requireNonNull(spawnService, "spawnService");
    }

    @Override
    public Location spawn(World world) {
        return spawnService.getSpawnOrWorldSpawn(world);
    }
}
