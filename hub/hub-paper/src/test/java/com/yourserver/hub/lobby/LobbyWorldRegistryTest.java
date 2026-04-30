package com.yourserver.hub.lobby;

import com.yourserver.hub.config.ConfigSchemas;
import com.yourserver.hub.config.model.CommandSettings;
import com.yourserver.hub.config.model.ConfigMetadata;
import com.yourserver.hub.config.model.DebugSettings;
import com.yourserver.hub.config.model.HotbarSettings;
import com.yourserver.hub.config.model.JoinCleanupSettings;
import com.yourserver.hub.config.model.JoinSettings;
import com.yourserver.hub.config.model.LobbyDistributionSettings;
import com.yourserver.hub.config.model.LobbyDistributionStrategy;
import com.yourserver.hub.config.model.LobbyWorldSettings;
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
import org.bukkit.World;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiPredicate;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LobbyWorldRegistryTest {
    @Test
    void mainHubRoleProducesEmptyCandidates() {
        FakeResolver resolver = new FakeResolver();
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MAIN_HUB, true, validWorlds()), resolver);

        registry.refresh();

        assertTrue(registry.candidates().isEmpty());
    }

    @Test
    void disabledDistributionProducesEmptyCandidates() {
        FakeResolver resolver = new FakeResolver();
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MODE_LOBBY, false, validWorlds()), resolver);

        registry.refresh();

        assertTrue(registry.candidates().isEmpty());
    }

    @Test
    void loadedWorldBecomesLoadedCandidateWithPlayerCount() {
        FakeResolver resolver = new FakeResolver();
        World world = resolver.addWorld("tntrun-lobby-1", 12);
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MODE_LOBBY, true, validWorlds()), resolver);

        registry.refresh();

        LobbyWorldCandidate candidate = registry.candidates().get(0);
        assertEquals("tntrun-lobby-1", candidate.name());
        assertSame(world, candidate.world());
        assertEquals(LobbyWorldState.LOADED, candidate.state());
        assertEquals(12, candidate.currentPlayers());
        assertEquals(50, candidate.capacity());
        assertEquals(40, candidate.softCapacity());
        assertEquals("tntrun-lobby-1", candidate.spawnId());
    }

    @Test
    void missingWorldBecomesMissingCandidate() {
        FakeResolver resolver = new FakeResolver();
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MODE_LOBBY, true, validWorlds()), resolver);

        registry.refresh();

        LobbyWorldCandidate candidate = registry.candidates().get(0);
        assertEquals(LobbyWorldState.FOLDER_MISSING, candidate.state());
        assertEquals(0, candidate.currentPlayers());
    }

    @Test
    void existingFolderIsLoadedWhenAutoLoadIsEnabled() {
        FakeResolver resolver = new FakeResolver();
        resolver.addWorldFolder("tntrun-lobby-1", 6);
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MODE_LOBBY, true, validWorlds()), resolver);

        registry.refresh();

        LobbyWorldCandidate candidate = registry.candidates().get(0);
        assertEquals(LobbyWorldState.LOADED, candidate.state());
        assertEquals(6, candidate.currentPlayers());
        assertTrue(resolver.loadedWorlds.contains("tntrun-lobby-1"));
    }

    @Test
    void existingFolderStaysUnloadedWhenAutoLoadIsDisabled() {
        FakeResolver resolver = new FakeResolver();
        resolver.addWorldFolder("tntrun-lobby-1", 6);
        RuntimeConfig runtime = runtime(ServerRole.MODE_LOBBY, true, validWorlds(), false);
        LobbyWorldRegistry registry = registry(runtime, resolver);

        registry.refresh();

        assertEquals(LobbyWorldState.UNLOADED, registry.candidates().get(0).state());
        assertTrue(resolver.loadedWorlds.isEmpty());
    }

    @Test
    void loadOperationLoadsExistingConfiguredFolderAndRefreshesSnapshot() {
        FakeResolver resolver = new FakeResolver();
        resolver.addWorldFolder("tntrun-lobby-1", 6);
        RuntimeConfig runtime = runtime(ServerRole.MODE_LOBBY, true, validWorlds(), false);
        LobbyWorldRegistry registry = registry(runtime, resolver);

        registry.refresh();
        LobbyWorldOperationResult result = registry.load("tntrun-lobby-1");

        assertEquals(LobbyWorldOperationStatus.SUCCESS, result.status());
        assertEquals(LobbyWorldState.LOADED, result.state());
        assertEquals(LobbyWorldState.LOADED, registry.candidates().get(0).state());
        assertEquals(6, registry.candidates().get(0).currentPlayers());
        assertTrue(resolver.loadedWorlds.contains("tntrun-lobby-1"));
    }

    @Test
    void loadOperationDoesNotCreateMissingFolder() {
        FakeResolver resolver = new FakeResolver();
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MODE_LOBBY, true, validWorlds()), resolver);

        LobbyWorldOperationResult result = registry.load("tntrun-lobby-1");

        assertEquals(LobbyWorldOperationStatus.FOLDER_MISSING, result.status());
        assertEquals(LobbyWorldState.FOLDER_MISSING, result.state());
        assertTrue(resolver.loadedWorlds.isEmpty());
    }

    @Test
    void drainOperationMakesLoadedWorldUnavailableForNewAssignments() {
        FakeResolver resolver = new FakeResolver();
        resolver.addWorld("tntrun-lobby-1", 4);
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MODE_LOBBY, true, validWorlds()), resolver);

        registry.refresh();
        LobbyWorldOperationResult result = registry.drain("tntrun-lobby-1");

        assertEquals(LobbyWorldOperationStatus.SUCCESS, result.status());
        assertEquals(LobbyWorldState.DRAINING, result.state());
        LobbyWorldCandidate candidate = registry.candidates().get(0);
        assertEquals(LobbyWorldState.DRAINING, candidate.state());
        assertEquals(4, candidate.currentPlayers());
        assertEquals(false, candidate.acceptingNewPlayers());
    }

    @Test
    void drainOperationRejectsUnloadedWorld() {
        FakeResolver resolver = new FakeResolver();
        resolver.addWorldFolder("tntrun-lobby-1", 0);
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MODE_LOBBY, true, validWorlds(), false), resolver);

        registry.refresh();
        LobbyWorldOperationResult result = registry.drain("tntrun-lobby-1");

        assertEquals(LobbyWorldOperationStatus.NOT_LOADED, result.status());
        assertEquals(LobbyWorldState.UNLOADED, result.state());
    }

    @Test
    void loadFailureBecomesLoadFailedCandidate() {
        FakeResolver resolver = new FakeResolver();
        resolver.addWorldFolder("tntrun-lobby-1", 0);
        resolver.failLoad("tntrun-lobby-1");
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MODE_LOBBY, true, validWorlds()), resolver);

        registry.refresh();

        assertEquals(LobbyWorldState.LOAD_FAILED, registry.candidates().get(0).state());
    }

    @Test
    void invalidPerWorldSpawnBecomesSpawnInvalidCandidate() {
        FakeResolver resolver = new FakeResolver();
        World world = resolver.addWorld("tntrun-lobby-1", 2);
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MODE_LOBBY, true, validWorlds()), resolver,
                (spawnId, candidateWorld) -> false);

        registry.refresh();

        LobbyWorldCandidate candidate = registry.candidates().get(0);
        assertSame(world, candidate.world());
        assertEquals(LobbyWorldState.SPAWN_INVALID, candidate.state());
        assertEquals(2, candidate.currentPlayers());
    }

    @Test
    void disabledWorldBecomesDisabledCandidate() {
        FakeResolver resolver = new FakeResolver();
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MODE_LOBBY, true,
                List.of(new LobbyWorldSettings("tntrun-lobby-1", false, true, 50, 40, "tntrun-lobby-1"))),
                resolver);

        registry.refresh();

        assertEquals(LobbyWorldState.DISABLED, registry.candidates().get(0).state());
    }

    @Test
    void loadedWorldThatDoesNotAcceptNewPlayersBecomesDraining() {
        FakeResolver resolver = new FakeResolver();
        resolver.addWorld("tntrun-lobby-1", 7);
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MODE_LOBBY, true,
                List.of(new LobbyWorldSettings("tntrun-lobby-1", true, false, 50, 40, "tntrun-lobby-1"))),
                resolver);

        registry.refresh();

        LobbyWorldCandidate candidate = registry.candidates().get(0);
        assertEquals(LobbyWorldState.DRAINING, candidate.state());
        assertEquals(7, candidate.currentPlayers());
    }

    @Test
    void capacityBelowCurrentPlayersKeepsLoadedSnapshotWithoutMovingPlayers() {
        FakeResolver resolver = new FakeResolver();
        resolver.addWorld("tntrun-lobby-1", 12);
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MODE_LOBBY, true,
                List.of(new LobbyWorldSettings("tntrun-lobby-1", true, true, 10, 8, "tntrun-lobby-1"))),
                resolver);

        registry.refresh();

        LobbyWorldCandidate candidate = registry.candidates().get(0);
        assertEquals(LobbyWorldState.LOADED, candidate.state());
        assertEquals(12, candidate.currentPlayers());
        assertEquals(10, candidate.capacity());
    }

    @Test
    void distributionDisabledAfterReloadClearsCandidates() {
        FakeResolver resolver = new FakeResolver();
        resolver.addWorld("tntrun-lobby-1", 4);
        AtomicReference<RuntimeConfig> runtime = new AtomicReference<>(
                runtime(ServerRole.MODE_LOBBY, true, validWorlds()));
        Logger logger = Logger.getLogger("LobbyWorldRegistryTest-" + System.nanoTime());
        logger.setUseParentHandlers(false);
        LobbyWorldRegistry registry = new LobbyWorldRegistry(runtime::get, resolver, (spawnId, world) -> true,
                () -> true, logger);

        registry.refresh();
        assertEquals(1, registry.candidates().size());

        runtime.set(runtime(ServerRole.MODE_LOBBY, false, validWorlds()));
        registry.refresh();

        assertTrue(registry.candidates().isEmpty());
    }

    @Test
    void candidatesKeepConfigOrder() {
        FakeResolver resolver = new FakeResolver();
        resolver.addWorld("tntrun-lobby-2", 2);
        resolver.addWorld("tntrun-lobby-1", 1);
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MODE_LOBBY, true, List.of(
                new LobbyWorldSettings("tntrun-lobby-2", true, true, 50, 40, "tntrun-lobby-2"),
                new LobbyWorldSettings("tntrun-lobby-1", true, true, 50, 40, "tntrun-lobby-1")
        )), resolver);

        registry.refresh();

        assertEquals(List.of("tntrun-lobby-2", "tntrun-lobby-1"),
                registry.candidates().stream().map(LobbyWorldCandidate::name).toList());
    }

    @Test
    void candidatesSnapshotIsImmutable() {
        FakeResolver resolver = new FakeResolver();
        resolver.addWorld("tntrun-lobby-1", 1);
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MODE_LOBBY, true, validWorlds()), resolver);

        registry.refresh();

        assertThrows(UnsupportedOperationException.class, () -> registry.candidates().clear());
    }

    @Test
    void refreshFailureForOneWorldDoesNotStopOtherWorlds() {
        FakeResolver resolver = new FakeResolver();
        resolver.failWorld("broken-lobby");
        resolver.addWorld("tntrun-lobby-1", 3);
        LobbyWorldRegistry registry = registry(runtime(ServerRole.MODE_LOBBY, true, List.of(
                new LobbyWorldSettings("broken-lobby", true, true, 50, 40, "broken-lobby"),
                new LobbyWorldSettings("tntrun-lobby-1", true, true, 50, 40, "tntrun-lobby-1")
        )), resolver);

        registry.refresh();

        assertEquals(LobbyWorldState.FAILED, registry.candidates().get(0).state());
        assertEquals(LobbyWorldState.LOADED, registry.candidates().get(1).state());
        assertEquals(3, registry.candidates().get(1).currentPlayers());
    }

    private LobbyWorldRegistry registry(RuntimeConfig runtimeConfig, FakeResolver resolver) {
        return registry(runtimeConfig, resolver, (spawnId, world) -> true);
    }

    private LobbyWorldRegistry registry(RuntimeConfig runtimeConfig, FakeResolver resolver,
                                        BiPredicate<String, World> spawnValidator) {
        Logger logger = Logger.getLogger("LobbyWorldRegistryTest-" + System.nanoTime());
        logger.setUseParentHandlers(false);
        return new LobbyWorldRegistry(() -> runtimeConfig, resolver, spawnValidator, () -> true, logger);
    }

    private RuntimeConfig runtime(ServerRole role, boolean distributionEnabled, List<LobbyWorldSettings> worlds) {
        return runtime(role, distributionEnabled, worlds, true);
    }

    private RuntimeConfig runtime(ServerRole role, boolean distributionEnabled, List<LobbyWorldSettings> worlds,
                                  boolean autoLoadWorldsOnStart) {
        return new RuntimeConfig(
                new ConfigMetadata(ConfigSchemas.CURRENT, Instant.EPOCH),
                new ServerSettings("mode-lobby-tntrun", role, role == ServerRole.MODE_LOBBY ? "tntrun" : ""),
                new LobbyDistributionSettings(distributionEnabled, "tntrun", LobbyDistributionStrategy.LEAST_PLAYERS,
                        autoLoadWorldsOnStart, true, 4, "tntrun-lobby-1", worlds),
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

    private List<LobbyWorldSettings> validWorlds() {
        return List.of(new LobbyWorldSettings("tntrun-lobby-1", true, true, 50, 40, "tntrun-lobby-1"));
    }

    private static final class FakeResolver implements LobbyWorldResolver {
        private final Map<String, World> worlds = new java.util.LinkedHashMap<>();
        private final IdentityHashMap<World, Integer> playerCounts = new IdentityHashMap<>();
        private final Map<String, Integer> folderPlayerCounts = new java.util.LinkedHashMap<>();
        private final List<String> failingWorlds = new ArrayList<>();
        private final List<String> failingLoads = new ArrayList<>();
        private final List<String> loadedWorlds = new ArrayList<>();

        World addWorld(String name, int playerCount) {
            folderPlayerCounts.put(name, playerCount);
            World world = worldProxy(name);
            worlds.put(name, world);
            playerCounts.put(world, playerCount);
            return world;
        }

        void addWorldFolder(String name, int playerCount) {
            folderPlayerCounts.put(name, playerCount);
        }

        void failWorld(String name) {
            folderPlayerCounts.putIfAbsent(name, 0);
            failingWorlds.add(name);
        }

        void failLoad(String name) {
            failingLoads.add(name);
        }

        @Override
        public World world(String name) {
            if (failingWorlds.contains(name)) {
                throw new IllegalStateException("resolver failed for " + name);
            }
            return worlds.get(name);
        }

        @Override
        public boolean worldFolderExists(String name) {
            return folderPlayerCounts.containsKey(name);
        }

        @Override
        public World loadWorld(String name) {
            if (failingLoads.contains(name)) {
                throw new IllegalStateException("load failed for " + name);
            }
            if (!folderPlayerCounts.containsKey(name)) {
                return null;
            }
            loadedWorlds.add(name);
            return addWorld(name, folderPlayerCounts.get(name));
        }

        @Override
        public int playerCount(World world) {
            return playerCounts.getOrDefault(world, 0);
        }

        private World worldProxy(String name) {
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
}
