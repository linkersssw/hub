package com.yourserver.hub.lobby.provisioning;

import com.yourserver.hub.config.ConfigSchemas;
import com.yourserver.hub.config.model.CommandSettings;
import com.yourserver.hub.config.model.ConfigMetadata;
import com.yourserver.hub.config.model.DebugSettings;
import com.yourserver.hub.config.model.HotbarSettings;
import com.yourserver.hub.config.model.JoinCleanupSettings;
import com.yourserver.hub.config.model.JoinSettings;
import com.yourserver.hub.config.model.LobbyDistributionSettings;
import com.yourserver.hub.config.model.LobbyDistributionStrategy;
import com.yourserver.hub.config.model.MenuDiscovery;
import com.yourserver.hub.config.model.MessageRegistry;
import com.yourserver.hub.config.model.PlaceholderSettings;
import com.yourserver.hub.config.model.ProtectionSettings;
import com.yourserver.hub.config.model.ProxyFallbackMode;
import com.yourserver.hub.config.model.ProxyFallbackSettings;
import com.yourserver.hub.config.model.ProxyMode;
import com.yourserver.hub.config.model.ProxySettings;
import com.yourserver.hub.config.model.RuntimeConfig;
import com.yourserver.hub.config.model.ServerRole;
import com.yourserver.hub.config.model.ServerSettings;
import com.yourserver.hub.config.model.ServerStatusSettings;
import com.yourserver.hub.config.model.SpawnData;
import com.yourserver.hub.config.model.SpawnSettings;
import com.yourserver.hub.config.model.VisibilitySettings;
import com.yourserver.hub.config.model.WorldSettings;
import com.yourserver.hub.scope.WorldScopeMode;
import com.yourserver.hub.visibility.VisibilityMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LobbySpawnChunkPreloaderTest {
    @Test
    void disabledPreloadDoesNothing() {
        List<String> loadedChunks = new ArrayList<>();
        World world = world("tntrun-lobby-1");
        LobbySpawnChunkPreloader preloader = preloader(
                runtime(false, 2),
                ignored -> new Location(world, 0.0D, 80.0D, 0.0D),
                (ignored, chunkX, chunkZ) -> loadedChunks.add(chunkX + ":" + chunkZ)
        );

        SpawnChunkPreloadResult result = preloader.preload(world);

        assertEquals(SpawnChunkPreloadStatus.SKIPPED_DISABLED, result.status());
        assertEquals(0, result.loadedChunks());
        assertTrue(loadedChunks.isEmpty());
    }

    @Test
    void unavailableSpawnDoesNotThrowOrLoadChunks() {
        List<String> loadedChunks = new ArrayList<>();
        World world = world("tntrun-lobby-1");
        LobbySpawnChunkPreloader preloader = preloader(
                runtime(true, 2),
                ignored -> null,
                (ignored, chunkX, chunkZ) -> loadedChunks.add(chunkX + ":" + chunkZ)
        );

        SpawnChunkPreloadResult result = preloader.preload(world);

        assertEquals(SpawnChunkPreloadStatus.SPAWN_UNAVAILABLE, result.status());
        assertEquals(0, result.loadedChunks());
        assertTrue(loadedChunks.isEmpty());
    }

    @Test
    void radiusOneLoadsNineChunksAroundSpawnChunk() {
        List<String> loadedChunks = new ArrayList<>();
        World world = world("tntrun-lobby-1");
        LobbySpawnChunkPreloader preloader = preloader(
                runtime(true, 1),
                ignored -> new Location(world, 32.0D, 80.0D, -1.0D),
                (ignored, chunkX, chunkZ) -> loadedChunks.add(chunkX + ":" + chunkZ)
        );

        SpawnChunkPreloadResult result = preloader.preload(world);

        assertEquals(SpawnChunkPreloadStatus.PRELOADED, result.status());
        assertEquals(9, result.requestedChunks());
        assertEquals(9, result.loadedChunks());
        assertEquals(List.of(
                "1:-2", "1:-1", "1:0",
                "2:-2", "2:-1", "2:0",
                "3:-2", "3:-1", "3:0"
        ), loadedChunks);
    }

    @Test
    void radiusZeroLoadsOnlySpawnChunk() {
        List<String> loadedChunks = new ArrayList<>();
        World world = world("tntrun-lobby-1");
        LobbySpawnChunkPreloader preloader = preloader(
                runtime(true, 0),
                ignored -> new Location(world, 31.0D, 80.0D, 31.0D),
                (ignored, chunkX, chunkZ) -> loadedChunks.add(chunkX + ":" + chunkZ)
        );

        SpawnChunkPreloadResult result = preloader.preload(world);

        assertEquals(SpawnChunkPreloadStatus.PRELOADED, result.status());
        assertEquals(1, result.requestedChunks());
        assertEquals(1, result.loadedChunks());
        assertEquals(List.of("1:1"), loadedChunks);
    }

    @Test
    void chunkLoadFailureReturnsFailedResultWithPartialCount() {
        World world = world("tntrun-lobby-1");
        LobbySpawnChunkPreloader preloader = preloader(
                runtime(true, 1),
                ignored -> new Location(world, 0.0D, 80.0D, 0.0D),
                (ignored, chunkX, chunkZ) -> {
                    if (chunkX == -1 && chunkZ == 0) {
                        throw new IllegalStateException("chunk failed");
                    }
                }
        );

        SpawnChunkPreloadResult result = preloader.preload(world);

        assertEquals(SpawnChunkPreloadStatus.FAILED, result.status());
        assertEquals(9, result.requestedChunks());
        assertEquals(1, result.loadedChunks());
        assertTrue(result.message().contains("chunk failed"));
    }

    private LobbySpawnChunkPreloader preloader(RuntimeConfig runtimeConfig,
                                               java.util.function.Function<World, Location> spawnResolver,
                                               ChunkLoader chunkLoader) {
        Logger logger = Logger.getLogger("LobbySpawnChunkPreloaderTest-" + System.nanoTime());
        logger.setUseParentHandlers(false);
        return new LobbySpawnChunkPreloader(() -> runtimeConfig, spawnResolver, chunkLoader, logger);
    }

    private RuntimeConfig runtime(boolean preloadEnabled, int radius) {
        return new RuntimeConfig(
                new ConfigMetadata(ConfigSchemas.CURRENT, Instant.EPOCH),
                new ServerSettings("mode-lobby-tntrun", ServerRole.MODE_LOBBY, "tntrun"),
                new LobbyDistributionSettings(true, "tntrun", LobbyDistributionStrategy.LEAST_PLAYERS,
                        true, preloadEnabled, radius, "tntrun-lobby-1", List.of()),
                new CommandSettings("hub.admin", "", "hub", "hub.admin"),
                new DebugSettings(false),
                new WorldSettings(WorldScopeMode.ALL, Set.of()),
                new SpawnSettings(true, true, true),
                new JoinSettings(true, true, true, true,
                        new JoinCleanupSettings(true, false, false), GameMode.ADVENTURE, List.of()),
                new ProxySettings(ProxyMode.VELOCITY, "hub:connect", 5000, 2000,
                        new ProxyFallbackSettings(false, ProxyFallbackMode.BUNGEE_COMPAT, "BungeeCord")),
                new ServerStatusSettings(true, "hub:status", 5, 3000, 15, 128, true,
                        new ServerStatusSettings.ClickSettings(true, true,
                                ServerStatusSettings.UnknownPolicy.ALLOW)),
                new ProtectionSettings(true, true, true, true, true, true, true,
                        true, true, true, true, true, 1500),
                new VisibilitySettings(true, VisibilityMode.SHOWN, 3000),
                new PlaceholderSettings(true),
                new HotbarSettings(true, Map.of()),
                new MenuDiscovery(Map.of()),
                new MessageRegistry(Map.of()),
                new SpawnData(Optional.empty())
        );
    }

    private World world(String name) {
        return (World) Proxy.newProxyInstance(
                World.class.getClassLoader(),
                new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName", "toString" -> name;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
    }
}
