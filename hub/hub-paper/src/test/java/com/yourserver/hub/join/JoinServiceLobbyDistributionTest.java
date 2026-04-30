package com.yourserver.hub.join;

import com.yourserver.hub.action.ActionService;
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
import com.yourserver.hub.lobby.LobbyAssignmentResult;
import com.yourserver.hub.lobby.LobbyAssignmentStatus;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.scope.WorldScopeMode;
import com.yourserver.hub.spawn.SpawnTeleportReason;
import com.yourserver.hub.visibility.VisibilityMode;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class JoinServiceLobbyDistributionTest {
    @Test
    void mainHubUsesLegacyJoinFlowAndDoesNotAssignLobby() {
        Harness harness = new Harness(runtime(ServerRole.MAIN_HUB, true, true));

        harness.service.handleJoin(harness.player);

        assertEquals(0, harness.assignCalls.get());
        assertEquals(1, harness.spawnCalls.get());
        assertEquals(1, harness.hotbarCalls.get());
    }

    @Test
    void disabledDistributionUsesLegacyJoinFlowAndDoesNotAssignLobby() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, false, true));

        harness.service.handleJoin(harness.player);

        assertEquals(0, harness.assignCalls.get());
        assertEquals(1, harness.spawnCalls.get());
        assertEquals(1, harness.hotbarCalls.get());
    }

    @Test
    void enabledDistributionSuccessDoesNotUseGlobalSpawnAndRunsPostJoin() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true, true));
        harness.assignment = CompletableFuture.completedFuture(LobbyAssignmentResult.success(""));

        harness.service.handleJoin(harness.player);

        assertEquals(1, harness.assignCalls.get());
        assertEquals(0, harness.spawnCalls.get());
        assertEquals(1, harness.hotbarCalls.get());
        assertTrue(harness.feedback.isEmpty());
    }

    @Test
    void adminSeesAssignmentFeedbackAfterSuccessfulTeleport() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true, true));
        harness.permitted.set(true);
        harness.assignment = CompletableFuture.completedFuture(LobbyAssignmentResult.success("tntrun-lobby-1")
                .withDiagnostics("least-live-players,below-soft-capacity", 3, 50));

        harness.service.handleJoin(harness.player);

        assertTrue(harness.feedback.stream().anyMatch(message -> message.contains("Назначен в <yellow>tntrun-lobby-1")));
        assertTrue(harness.feedback.stream().anyMatch(message -> message.contains("меньше всего онлайн")));
        assertTrue(harness.feedback.stream().anyMatch(message -> message.contains("3/50")));
        assertTrue(harness.feedback.stream().anyMatch(message -> message.contains("Телепорт: <green>успешно")));
    }

    @Test
    void failedDistributionRedirectsModeLobbyToHubWithoutGlobalSpawn() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true, true));
        harness.assignment = CompletableFuture.completedFuture(LobbyAssignmentResult.failed(
                LobbyAssignmentStatus.NO_AVAILABLE_LOBBY, "NO_AVAILABLE_LOBBY"));

        harness.service.handleJoin(harness.player);

        assertEquals(1, harness.assignCalls.get());
        assertEquals(0, harness.spawnCalls.get());
        assertEquals(1, harness.proxyConnectCalls.get());
        assertEquals("hub", harness.lastProxyTarget);
        assertEquals(0, harness.hotbarCalls.get());
        assertTrue(harness.feedback.isEmpty());
    }

    @Test
    void adminSeesAssignmentFailureAndRedirectFeedback() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true, true));
        harness.permitted.set(true);
        harness.assignment = CompletableFuture.completedFuture(LobbyAssignmentResult.failed(
                        LobbyAssignmentStatus.NO_AVAILABLE_LOBBY, "NO_AVAILABLE_LOBBY")
                .withDiagnostics("all-selected-candidates-full", -1, -1));

        harness.service.handleJoin(harness.player);

        assertTrue(harness.feedback.stream().anyMatch(message -> message.contains("Нет доступного лобби-мира: все заполнены")));
        assertTrue(harness.feedback.stream().anyMatch(message -> message.contains("Телепорт: <red>NO_AVAILABLE_LOBBY")));
        assertTrue(harness.feedback.stream().anyMatch(message -> message.contains("Перенаправлен на <white>hub")));
    }

    @Test
    void failedDistributionDoesNotUseGlobalSpawnEvenWhenSpawnIsAvailable() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true, true));
        harness.assignment = CompletableFuture.completedFuture(LobbyAssignmentResult.failed(
                LobbyAssignmentStatus.TELEPORT_FAILED, "TELEPORT_FAILED"));

        harness.service.handleJoin(harness.player);

        assertEquals(0, harness.spawnCalls.get());
        assertEquals(1, harness.proxyConnectCalls.get());
        assertEquals(0, harness.hotbarCalls.get());
    }

    @Test
    void playerOfflineDuringDistributionCallbackSkipsPostJoinAndFallback() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true, true));
        CompletableFuture<LobbyAssignmentResult> pending = new CompletableFuture<>();
        harness.assignment = pending;

        harness.service.handleJoin(harness.player);
        harness.online.set(false);
        pending.complete(LobbyAssignmentResult.success("tntrun-lobby-1"));

        assertEquals(1, harness.assignCalls.get());
        assertEquals(0, harness.spawnCalls.get());
        assertEquals(0, harness.hotbarCalls.get());
    }

    @Test
    void exceptionalDistributionFutureRedirectsModeLobbyToHub() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true, true));
        harness.assignment = CompletableFuture.failedFuture(new IllegalStateException("boom"));

        harness.service.handleJoin(harness.player);

        assertEquals(1, harness.assignCalls.get());
        assertEquals(0, harness.spawnCalls.get());
        assertEquals(1, harness.proxyConnectCalls.get());
        assertEquals(0, harness.hotbarCalls.get());
    }

    private RuntimeConfig runtime(ServerRole role, boolean distributionEnabled, boolean teleportOnJoin) {
        return new RuntimeConfig(
                new ConfigMetadata(ConfigSchemas.CURRENT, Instant.EPOCH),
                new ServerSettings("mode-lobby-tntrun", role, role == ServerRole.MODE_LOBBY ? "tntrun" : ""),
                new LobbyDistributionSettings(distributionEnabled, "tntrun", LobbyDistributionStrategy.LEAST_PLAYERS,
                        true, true, 4, "tntrun-lobby-1",
                        List.of(new LobbyWorldSettings("tntrun-lobby-1", true, true, 50, 40,
                                "tntrun-lobby-1"))),
                new CommandSettings("hub.admin", "", "hub", "hub.admin"),
                new DebugSettings(false),
                new WorldSettings(WorldScopeMode.ALL, Set.of()),
                new SpawnSettings(teleportOnJoin, true, true),
                new JoinSettings(false, true, true, true,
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
                new MessageRegistry(Map.of(
                        MessageKey.VALUE_EMPTY.path(), "пусто",
                        MessageKey.VALUE_REASON_ALL_FULL.path(), "все заполнены",
                        MessageKey.VALUE_REASON_NO_READY_CANDIDATES.path(), "нет готовых кандидатов",
                        MessageKey.VALUE_REASON_LEAST_LIVE_BELOW_SOFT.path(),
                        "меньше всего онлайн, ниже мягкого лимита",
                        MessageKey.VALUE_REASON_NO_AVAILABLE_CANDIDATE.path(), "нет доступного кандидата"
                )),
                new SpawnData(Optional.empty())
        );
    }

    private final class Harness {
        private final RuntimeConfig runtimeConfig;
        private final AtomicInteger assignCalls = new AtomicInteger();
        private final AtomicInteger spawnCalls = new AtomicInteger();
        private final AtomicInteger proxyConnectCalls = new AtomicInteger();
        private final AtomicInteger hotbarCalls = new AtomicInteger();
        private final AtomicBoolean online = new AtomicBoolean(true);
        private final AtomicBoolean permitted = new AtomicBoolean(false);
        private final List<String> feedback = new ArrayList<>();
        private final Player player = player(online, permitted);
        private String lastProxyTarget = "";
        private CompletableFuture<LobbyAssignmentResult> assignment =
                CompletableFuture.completedFuture(LobbyAssignmentResult.success(""));
        private CompletableFuture<Boolean> spawnResult = CompletableFuture.completedFuture(true);
        private final JoinService service;

        Harness(RuntimeConfig runtimeConfig) {
            this.runtimeConfig = runtimeConfig;
            Logger logger = Logger.getLogger("JoinServiceLobbyDistributionTest-" + System.nanoTime());
            logger.setUseParentHandlers(false);
            this.service = new JoinService(
                    () -> runtimeConfig,
                    null,
                    new ActionService(),
                    ignored -> true,
                    ignored -> true,
                    (player, serverId) -> {
                        proxyConnectCalls.incrementAndGet();
                        lastProxyTarget = serverId;
                    },
                    player -> hotbarCalls.incrementAndGet(),
                    new ImmediateScheduler(),
                    player -> {
                        assignCalls.incrementAndGet();
                        return assignment;
                    },
                    (player, reason) -> {
                        if (reason == SpawnTeleportReason.JOIN) {
                            spawnCalls.incrementAndGet();
                        }
                        return spawnResult;
                    },
                    () -> true,
                    logger,
                    (player, key, placeholders) -> feedback.add(render(key, placeholders))
            );
        }

        private String render(MessageKey key, Map<String, String> placeholders) {
            String rendered = messages().getOrDefault(key, key.path());
            for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                rendered = rendered.replace("<" + entry.getKey() + ">", entry.getValue());
            }
            return rendered;
        }

        private Map<MessageKey, String> messages() {
            return Map.ofEntries(
                    Map.entry(MessageKey.LOBBY_ASSIGNMENT_ASSIGNED,
                            "<dark_gray>[LobbyDebug]</dark_gray> <green>Назначен в <yellow><world_name></yellow>.</green>"),
                    Map.entry(MessageKey.LOBBY_ASSIGNMENT_REASON,
                            "<dark_gray>[LobbyDebug]</dark_gray> <gray>Причина: <white><reason></white></gray>"),
                    Map.entry(MessageKey.LOBBY_ASSIGNMENT_TELEPORT_SUCCESS,
                            "<dark_gray>[LobbyDebug]</dark_gray> <gray>Телепорт: <green>успешно</green></gray>"),
                    Map.entry(MessageKey.LOBBY_ASSIGNMENT_TELEPORT_STATUS,
                            "<dark_gray>[LobbyDebug]</dark_gray> <gray>Телепорт: <red><status></red></gray>"),
                    Map.entry(MessageKey.LOBBY_ASSIGNMENT_NO_WORLD,
                            "<dark_gray>[LobbyDebug]</dark_gray> <red>Нет доступного лобби-мира: <reason></red>"),
                    Map.entry(MessageKey.LOBBY_ASSIGNMENT_SPAWN_INVALID,
                            "<dark_gray>[LobbyDebug]</dark_gray> <red>Некорректный спавн для <world_name>: <reason></red>"),
                    Map.entry(MessageKey.LOBBY_ASSIGNMENT_FAILED_WORLD,
                            "<dark_gray>[LobbyDebug]</dark_gray> <red>Назначение в <world_name> не удалось: <reason></red>"),
                    Map.entry(MessageKey.LOBBY_ASSIGNMENT_FAILED,
                            "<dark_gray>[LobbyDebug]</dark_gray> <red>Назначение не удалось: <reason></red>"),
                    Map.entry(MessageKey.LOBBY_ASSIGNMENT_REDIRECTED,
                            "<dark_gray>[LobbyDebug]</dark_gray> <yellow>Перенаправлен на <white><server></white> после ошибки назначения.</yellow>")
            );
        }
    }

    private static final class ImmediateScheduler implements JoinTaskScheduler {
        @Override
        public void runTask(Runnable task) {
            task.run();
        }

        @Override
        public void runTaskLater(Runnable task, long delayTicks) {
            task.run();
        }
    }

    private Player player(AtomicBoolean online, AtomicBoolean permitted) {
        UUID uuid = UUID.randomUUID();
        World world = world("world");
        PlayerInventory inventory = inventory();
        return (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "isOnline" -> online.get();
                    case "hasPermission" -> ((String) args[0]).equals("hub.admin") && permitted.get();
                    case "getUniqueId" -> uuid;
                    case "getName", "toString" -> "Player";
                    case "getWorld" -> world;
                    case "getInventory" -> inventory;
                    case "getAttribute" -> args[0] == Attribute.MAX_HEALTH ? null : null;
                    case "getActivePotionEffects" -> List.of();
                    case "setHealth", "setFoodLevel", "setSaturation", "setFireTicks", "setFallDistance",
                            "setGameMode", "setItemOnCursor", "setExp", "setLevel", "setTotalExperience" -> null;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
    }

    private PlayerInventory inventory() {
        return (PlayerInventory) Proxy.newProxyInstance(
                PlayerInventory.class.getClassLoader(),
                new Class<?>[]{PlayerInventory.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "clear" -> null;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "Inventory";
                    default -> throw new UnsupportedOperationException(method.getName());
                }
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
