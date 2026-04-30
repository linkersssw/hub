package com.yourserver.hub.lobby.provisioning;

import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.RuntimeConfig;
import com.yourserver.hub.spawn.SpawnService;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Logger;

public final class LobbySpawnChunkPreloader {
    private final Supplier<RuntimeConfig> runtimeConfigSupplier;
    private final Function<World, Location> spawnResolver;
    private final ChunkLoader chunkLoader;
    private final Logger logger;

    public LobbySpawnChunkPreloader(JavaPlugin plugin, ConfigService configService, SpawnService spawnService) {
        this(
                Objects.requireNonNull(configService, "configService")::current,
                Objects.requireNonNull(spawnService, "spawnService")::getSpawnOrWorldSpawn,
                (world, chunkX, chunkZ) -> world.loadChunk(chunkX, chunkZ, true),
                Objects.requireNonNull(plugin, "plugin").getLogger()
        );
    }

    LobbySpawnChunkPreloader(Supplier<RuntimeConfig> runtimeConfigSupplier,
                             Function<World, Location> spawnResolver,
                             ChunkLoader chunkLoader,
                             Logger logger) {
        this.runtimeConfigSupplier = Objects.requireNonNull(runtimeConfigSupplier, "runtimeConfigSupplier");
        this.spawnResolver = Objects.requireNonNull(spawnResolver, "spawnResolver");
        this.chunkLoader = Objects.requireNonNull(chunkLoader, "chunkLoader");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    public SpawnChunkPreloadResult preload(World world) {
        if (world == null) {
            return new SpawnChunkPreloadResult("<unknown>", SpawnChunkPreloadStatus.SPAWN_UNAVAILABLE,
                    0, 0, 0, "world is not loaded");
        }

        RuntimeConfig runtimeConfig = runtimeConfigSupplier.get();
        int radius = Math.max(0, runtimeConfig.lobbyDistribution().preloadRadiusChunks());
        if (!runtimeConfig.lobbyDistribution().preloadSpawnChunksOnStart()) {
            return new SpawnChunkPreloadResult(world.getName(), SpawnChunkPreloadStatus.SKIPPED_DISABLED,
                    radius, 0, 0, "spawn chunk preload is disabled");
        }

        Location spawn;
        try {
            spawn = spawnResolver.apply(world);
        } catch (RuntimeException exception) {
            logger.warning("Could not resolve spawn for chunk preload in world '" + world.getName()
                    + "': " + exception.getMessage());
            return new SpawnChunkPreloadResult(world.getName(), SpawnChunkPreloadStatus.SPAWN_UNAVAILABLE,
                    radius, 0, 0, "spawn resolver failed: " + exception.getMessage());
        }

        if (spawn == null || spawn.getWorld() == null) {
            return new SpawnChunkPreloadResult(world.getName(), SpawnChunkPreloadStatus.SPAWN_UNAVAILABLE,
                    radius, 0, 0, "spawn is unavailable");
        }

        int spawnChunkX = spawn.getBlockX() >> 4;
        int spawnChunkZ = spawn.getBlockZ() >> 4;
        int requested = squareDiameter(radius) * squareDiameter(radius);
        int loaded = 0;
        try {
            for (int chunkX = spawnChunkX - radius; chunkX <= spawnChunkX + radius; chunkX++) {
                for (int chunkZ = spawnChunkZ - radius; chunkZ <= spawnChunkZ + radius; chunkZ++) {
                    chunkLoader.load(world, chunkX, chunkZ);
                    loaded++;
                }
            }
        } catch (RuntimeException exception) {
            logger.warning("Spawn chunk preload failed for world '" + world.getName()
                    + "': " + exception.getMessage());
            return new SpawnChunkPreloadResult(world.getName(), SpawnChunkPreloadStatus.FAILED,
                    radius, requested, loaded, "chunk preload failed: " + exception.getMessage());
        }

        logger.info("Preloaded " + loaded + " spawn chunk(s) for lobby world '" + world.getName()
                + "' with radius " + radius + ".");
        return new SpawnChunkPreloadResult(world.getName(), SpawnChunkPreloadStatus.PRELOADED,
                radius, requested, loaded, "preloaded " + loaded + " spawn chunks");
    }

    private int squareDiameter(int radius) {
        return radius * 2 + 1;
    }
}
