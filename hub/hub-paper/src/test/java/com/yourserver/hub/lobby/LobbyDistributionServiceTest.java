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
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LobbyDistributionServiceTest {
    @Test
    void mainHubIsSkipped() {
        LobbyAssignmentResult result = service(runtime(ServerRole.MAIN_HUB, true,
                LobbyDistributionStrategy.LEAST_PLAYERS), List.of(), spawnResolver(), successTeleporter())
                .assignOnJoin(player(true))
                .join();

        assertEquals(LobbyAssignmentStatus.SKIPPED_NOT_MODE_LOBBY, result.status());
    }

    @Test
    void disabledDistributionIsSkipped() {
        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, false,
                LobbyDistributionStrategy.LEAST_PLAYERS), List.of(), spawnResolver(), successTeleporter())
                .assignOnJoin(player(true))
                .join();

        assertEquals(LobbyAssignmentStatus.SKIPPED_DISABLED, result.status());
    }

    @Test
    void offlinePlayerIsSkipped() {
        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS), List.of(), spawnResolver(), successTeleporter())
                .assignOnJoin(player(false))
                .join();

        assertEquals(LobbyAssignmentStatus.PLAYER_OFFLINE, result.status());
    }

    @Test
    void noCandidatesFailsNoAvailableLobby() {
        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS), List.of(), spawnResolver(), successTeleporter())
                .assignOnJoin(player(true))
                .join();

        assertEquals(LobbyAssignmentStatus.NO_AVAILABLE_LOBBY, result.status());
    }

    @Test
    void noCandidatesRecordsAssignmentTelemetry() {
        LobbyDistributionService service = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS), List.of(), spawnResolver(), successTeleporter());

        service.assignOnJoin(player(true)).join();

        LobbyAssignmentDiagnosticsSnapshot snapshot = service.telemetry().lastAssignment().orElseThrow();
        assertEquals(LobbyAssignmentStatus.NO_AVAILABLE_LOBBY, snapshot.status());
        assertEquals("no-available-candidate", snapshot.selectedReason());
        assertTrue(snapshot.candidates().isEmpty());
    }

    @Test
    void unavailableCandidatesAreIgnored() {
        World world = world("loaded");
        World fullWorld = world("full", 50);
        List<LobbyWorldCandidate> candidates = List.of(
                candidate("missing", null, LobbyWorldState.MISSING, true, 0, 50),
                candidate("disabled", null, LobbyWorldState.DISABLED, true, 0, 50),
                candidate("draining", world, LobbyWorldState.DRAINING, false, 2, 50),
                candidate("full", fullWorld, LobbyWorldState.LOADED, true, 50, 50)
        );

        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS), candidates, spawnResolver(), successTeleporter())
                .assignOnJoin(player(true))
                .join();

        assertEquals(LobbyAssignmentStatus.NO_AVAILABLE_LOBBY, result.status());
    }

    @Test
    void leastPlayersChoosesLowestCurrentPlayers() {
        World worldA = world("a", 10);
        World worldB = world("b", 3);
        List<LobbyWorldCandidate> candidates = List.of(
                candidate("a", worldA, LobbyWorldState.LOADED, true, 10, 50),
                candidate("b", worldB, LobbyWorldState.LOADED, true, 3, 50)
        );

        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS), candidates, spawnResolver(), successTeleporter())
                .assignOnJoin(player(true))
                .join();

        assertTrue(result.success());
        assertEquals("b", result.worldName());
        assertEquals("least-live-players,below-soft-capacity", result.selectedReason());
        assertEquals(3, result.selectedLivePlayers());
        assertEquals(50, result.selectedCapacity());
    }

    @Test
    void successfulAssignmentRecordsSelectedWorldTelemetry() {
        World worldA = world("a", 10);
        World worldB = world("b", 3);
        LobbyDistributionService service = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS), List.of(
                candidate("a", worldA, LobbyWorldState.LOADED, true, 10, 50),
                candidate("b", worldB, LobbyWorldState.LOADED, true, 3, 50)
        ), spawnResolver(), successTeleporter());

        service.assignOnJoin(player(true)).join();

        LobbyAssignmentDiagnosticsSnapshot snapshot = service.telemetry().lastAssignment().orElseThrow();
        assertTrue(snapshot.success());
        assertEquals(LobbyAssignmentStatus.SUCCESS, snapshot.status());
        assertEquals("b", snapshot.worldName());
        assertEquals("b", snapshot.selectedWorld());
        assertEquals(3, snapshot.selectedLivePlayers());
        assertEquals("least-live-players,below-soft-capacity", snapshot.selectedReason());
        assertTrue(snapshot.candidates().stream().anyMatch(candidate -> candidate.startsWith("b:LOADED:")));
    }

    @Test
    void leastPlayersTieKeepsConfigOrder() {
        World worldA = world("a", 5);
        World worldB = world("b", 5);
        List<LobbyWorldCandidate> candidates = List.of(
                candidate("a", worldA, LobbyWorldState.LOADED, true, 5, 50),
                candidate("b", worldB, LobbyWorldState.LOADED, true, 5, 50)
        );

        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS), candidates, spawnResolver(), successTeleporter())
                .assignOnJoin(player(true))
                .join();

        assertEquals("a", result.worldName());
    }

    @Test
    void selectedWorldFullAtTeleportTimeTriesNextCandidate() {
        World fullWorld = world("a", 50);
        World availableWorld = world("b", 2);
        AtomicInteger teleportCalls = new AtomicInteger();

        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS),
                List.of(
                        candidate("a", fullWorld, LobbyWorldState.LOADED, true, 49, 50),
                        candidate("b", availableWorld, LobbyWorldState.LOADED, true, 2, 50)
                ),
                spawnResolver(),
                (player, location) -> {
                    teleportCalls.incrementAndGet();
                    return CompletableFuture.completedFuture(true);
                })
                .assignOnJoin(player(true))
                .join();

        assertTrue(result.success());
        assertEquals("b", result.worldName());
        assertEquals(1, teleportCalls.get());
    }

    @Test
    void allCandidatesFullAtTeleportTimeFailsNoAvailableLobby() {
        World world = world("a", 50);
        AtomicInteger teleportCalls = new AtomicInteger();

        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS),
                List.of(candidate("a", world, LobbyWorldState.LOADED, true, 49, 50)),
                spawnResolver(),
                (player, location) -> {
                    teleportCalls.incrementAndGet();
                    return CompletableFuture.completedFuture(true);
                })
                .assignOnJoin(player(true))
                .join();

        assertEquals(LobbyAssignmentStatus.NO_AVAILABLE_LOBBY, result.status());
        assertEquals("no-available-candidate", result.selectedReason());
        assertEquals(-1, result.selectedLivePlayers());
        assertEquals(0, teleportCalls.get());
    }

    @Test
    void livePlayerCountBeatsStaleRegistrySnapshotWhenSorting() {
        World staleLowSnapshot = world("a", 25);
        World staleHighSnapshot = world("b", 3);

        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS),
                List.of(
                        candidate("a", staleLowSnapshot, LobbyWorldState.LOADED, true, 0, 50),
                        candidate("b", staleHighSnapshot, LobbyWorldState.LOADED, true, 5, 50)
                ),
                spawnResolver(),
                successTeleporter())
                .assignOnJoin(player(true))
                .join();

        assertTrue(result.success());
        assertEquals("b", result.worldName());
    }

    @Test
    void candidatesOverSoftCapacityAreSortedAfterCandidatesBelowSoftCapacity() {
        World overSoft = world("a", 11);
        World underSoft = world("b", 20);

        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS),
                List.of(
                        candidate("a", overSoft, LobbyWorldState.LOADED, true, 11, 50, 10),
                        candidate("b", underSoft, LobbyWorldState.LOADED, true, 20, 50, 40)
                ),
                spawnResolver(),
                successTeleporter())
                .assignOnJoin(player(true))
                .join();

        assertTrue(result.success());
        assertEquals("b", result.worldName());
    }

    @Test
    void spawnUnavailableFails() {
        World world = world("a");

        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS),
                List.of(candidate("a", world, LobbyWorldState.LOADED, true, 1, 50)),
                ignored -> null,
                successTeleporter())
                .assignOnJoin(player(true))
                .join();

        assertEquals(LobbyAssignmentStatus.SPAWN_UNAVAILABLE, result.status());
    }

    @Test
    void spawnPointingToDifferentWorldFailsWithoutTeleport() {
        World targetWorld = world("a");
        World wrongWorld = world("world");
        AtomicInteger teleportCalls = new AtomicInteger();

        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS),
                List.of(candidate("a", targetWorld, LobbyWorldState.LOADED, true, 1, 50)),
                ignored -> new Location(wrongWorld, 0.5, 80.0, 0.5, 0.0f, 0.0f),
                (player, location) -> {
                    teleportCalls.incrementAndGet();
                    return CompletableFuture.completedFuture(true);
                })
                .assignOnJoin(player(true))
                .join();

        assertEquals(LobbyAssignmentStatus.SPAWN_UNAVAILABLE, result.status());
        assertEquals("SPAWN_WORLD_MISMATCH", result.reason());
        assertEquals(0, teleportCalls.get());
    }

    @Test
    void teleportFalseFails() {
        World world = world("a");

        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS),
                List.of(candidate("a", world, LobbyWorldState.LOADED, true, 1, 50)),
                spawnResolver(),
                (player, location) -> CompletableFuture.completedFuture(false))
                .assignOnJoin(player(true))
                .join();

        assertEquals(LobbyAssignmentStatus.TELEPORT_FAILED, result.status());
    }

    @Test
    void teleportFailureRecordsTelemetry() {
        World world = world("a");
        LobbyDistributionService service = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS),
                List.of(candidate("a", world, LobbyWorldState.LOADED, true, 1, 50)),
                spawnResolver(),
                (player, location) -> CompletableFuture.completedFuture(false));

        service.assignOnJoin(player(true)).join();

        LobbyAssignmentDiagnosticsSnapshot snapshot = service.telemetry().lastAssignment().orElseThrow();
        assertEquals(LobbyAssignmentStatus.TELEPORT_FAILED, snapshot.status());
        assertEquals("a", snapshot.worldName());
        assertEquals("a", snapshot.selectedWorld());
    }

    @Test
    void teleportExceptionFailsWithoutLeakingRawException() {
        World world = world("a");

        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS),
                List.of(candidate("a", world, LobbyWorldState.LOADED, true, 1, 50)),
                spawnResolver(),
                (player, location) -> CompletableFuture.failedFuture(new IllegalStateException("boom")))
                .assignOnJoin(player(true))
                .join();

        assertEquals(LobbyAssignmentStatus.TELEPORT_FAILED, result.status());
    }

    @Test
    void teleportStartExceptionFailsWithoutLeakingRawException() {
        World world = world("a");

        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.LEAST_PLAYERS),
                List.of(candidate("a", world, LobbyWorldState.LOADED, true, 1, 50)),
                spawnResolver(),
                (player, location) -> {
                    throw new IllegalStateException("boom");
                })
                .assignOnJoin(player(true))
                .join();

        assertEquals(LobbyAssignmentStatus.TELEPORT_FAILED, result.status());
    }

    @Test
    void unsupportedStrategyFailsExplicitly() {
        LobbyAssignmentResult result = service(runtime(ServerRole.MODE_LOBBY, true,
                LobbyDistributionStrategy.ROUND_ROBIN),
                List.of(candidate("a", world("a"), LobbyWorldState.LOADED, true, 1, 50)),
                spawnResolver(),
                successTeleporter())
                .assignOnJoin(player(true))
                .join();

        assertEquals(LobbyAssignmentStatus.UNSUPPORTED_STRATEGY, result.status());
        assertFalse(result.success());
    }

    private LobbyDistributionService service(RuntimeConfig runtimeConfig, List<LobbyWorldCandidate> candidates,
                                             LobbySpawnResolver spawnResolver, PlayerTeleporter teleporter) {
        Logger logger = Logger.getLogger("LobbyDistributionServiceTest-" + System.nanoTime());
        logger.setUseParentHandlers(false);
        return new LobbyDistributionService(() -> runtimeConfig, () -> candidates, spawnResolver, teleporter,
                () -> true, logger);
    }

    private LobbySpawnResolver spawnResolver() {
        return world -> new Location(world, 0.5, 80.0, 0.5, 0.0f, 0.0f);
    }

    private PlayerTeleporter successTeleporter() {
        return (player, location) -> CompletableFuture.completedFuture(true);
    }

    private LobbyWorldCandidate candidate(String name, World world, LobbyWorldState state,
                                          boolean acceptingNewPlayers, int currentPlayers, int capacity) {
        return candidate(name, world, state, acceptingNewPlayers, currentPlayers, capacity, Math.max(0, capacity - 10));
    }

    private LobbyWorldCandidate candidate(String name, World world, LobbyWorldState state,
                                          boolean acceptingNewPlayers, int currentPlayers, int capacity,
                                          int softCapacity) {
        return new LobbyWorldCandidate(name, world, state, acceptingNewPlayers, capacity, softCapacity,
                name, currentPlayers);
    }

    private Player player(boolean online) {
        UUID uuid = UUID.randomUUID();
        return (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "isOnline" -> online;
                    case "getUniqueId" -> uuid;
                    case "getName", "toString" -> "Player";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
    }

    private World world(String name) {
        return world(name, 0);
    }

    private World world(String name, int livePlayers) {
        return (World) Proxy.newProxyInstance(
                World.class.getClassLoader(),
                new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName", "toString" -> name;
                    case "getPlayers" -> java.util.Collections.nCopies(livePlayers, player(true));
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
    }

    private RuntimeConfig runtime(ServerRole role, boolean distributionEnabled, LobbyDistributionStrategy strategy) {
        return new RuntimeConfig(
                new ConfigMetadata(ConfigSchemas.CURRENT, Instant.EPOCH),
                new ServerSettings("mode-lobby-tntrun", role, role == ServerRole.MODE_LOBBY ? "tntrun" : ""),
                new LobbyDistributionSettings(distributionEnabled, "tntrun", strategy,
                        true, true, 4, "tntrun-lobby-1", List.of()),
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
}
