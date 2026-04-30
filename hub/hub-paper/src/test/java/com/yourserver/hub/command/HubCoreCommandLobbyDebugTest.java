package com.yourserver.hub.command;

import com.yourserver.hub.config.ConfigReloadResult;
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
import com.yourserver.hub.lobby.LobbyAssignmentDiagnosticsSnapshot;
import com.yourserver.hub.lobby.LobbyAssignmentStatus;
import com.yourserver.hub.lobby.LobbyWorldCandidate;
import com.yourserver.hub.lobby.LobbyWorldOperationResult;
import com.yourserver.hub.lobby.LobbyWorldOperationStatus;
import com.yourserver.hub.lobby.LobbyWorldState;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.reload.ReloadStatus;
import com.yourserver.hub.scope.WorldScopeMode;
import com.yourserver.hub.spawn.SpawnDebugSource;
import com.yourserver.hub.spawn.SpawnDebugStatus;
import com.yourserver.hub.visibility.VisibilityMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class HubCoreCommandLobbyDebugTest {
    @Test
    void mainHubDoesNotCrashWithEmptyCandidates() {
        Harness harness = new Harness(runtime(ServerRole.MAIN_HUB, false), List.of());

        harness.run("debug", "lobby");

        assertTrue(harness.outputContains("роль <white>MAIN_HUB"));
        assertTrue(harness.outputContains("Миры: <white>нет"));
    }

    @Test
    void disabledDistributionDoesNotCrashWithEmptyCandidates() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, false), List.of());

        harness.run("debug", "lobby");

        assertTrue(harness.outputContains("Распределение: <red>выключено"));
        assertTrue(harness.outputContains("кандидаты <white>0"));
    }

    @Test
    void reportsAvailabilityReasonsAndLoadedAvailability() {
        World world = world("loaded");
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true), List.of(
                candidate("missing", null, LobbyWorldState.MISSING, true, 0, 50),
                candidate("folder-missing", null, LobbyWorldState.FOLDER_MISSING, true, 0, 50),
                candidate("unloaded", null, LobbyWorldState.UNLOADED, true, 0, 50),
                candidate("load-failed", null, LobbyWorldState.LOAD_FAILED, true, 0, 50),
                candidate("spawn-invalid", world, LobbyWorldState.SPAWN_INVALID, true, 1, 50),
                candidate("disabled", null, LobbyWorldState.DISABLED, true, 0, 50),
                candidate("failed", null, LobbyWorldState.FAILED, true, 0, 50),
                candidate("draining", world, LobbyWorldState.DRAINING, false, 3, 50),
                candidate("full", world, LobbyWorldState.LOADED, true, 50, 50),
                candidate("ready", world, LobbyWorldState.LOADED, true, 7, 50)
        ));

        harness.run("debug", "lobby");

        assertTrue(harness.line("missing").contains("доступен <white>нет"));
        assertTrue(harness.line("missing").contains("причина <white>не найден"));
        assertTrue(harness.line("folder-missing").contains("причина <white>папка отсутствует"));
        assertTrue(harness.line("unloaded").contains("причина <white>не загружен"));
        assertTrue(harness.line("load-failed").contains("причина <white>ошибка загрузки"));
        assertTrue(harness.line("spawn-invalid").contains("причина <white>спавн некорректен"));
        assertTrue(harness.line("disabled").contains("причина <white>выключен"));
        assertTrue(harness.line("failed").contains("причина <white>ошибка"));
        assertTrue(harness.line("draining").contains("причина <white>закрывается"));
        assertTrue(harness.line("full").contains("причина <white>заполнен"));
        assertTrue(harness.line("ready").contains("доступен <white>да"));
        assertTrue(harness.line("ready").contains("причина <white>готов"));
    }

    @Test
    void reportsSpawnStatusAndRuntimeCounts() {
        World world = world("ready");
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true),
                List.of(candidate("ready", world, LobbyWorldState.LOADED, true, 1, 50)));
        harness.spawnStatus = new SpawnDebugStatus(true, SpawnDebugSource.PER_WORLD);
        harness.successfulReloads = 2L;
        harness.failedReloads = 1L;
        harness.lastReloadStatus = ReloadStatus.SUCCESS;

        harness.run("debug", "lobby");

        assertTrue(harness.outputContains("Перезагрузка: последняя <white>SUCCESS"));
        assertTrue(harness.outputContains("успешно <white>2"));
        assertTrue(harness.outputContains("ошибок <white>1"));
        assertTrue(harness.line("ready").contains("спавн мира <white>да"));
        assertTrue(harness.line("ready").contains("источник спавна <white>PER_WORLD"));
        assertTrue(harness.outputContains("состояния <white>LOADED=1"));
    }

    @Test
    void reportsLastAssignmentTelemetry() {
        World world = world("ready");
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true),
                List.of(candidate("ready", world, LobbyWorldState.LOADED, true, 1, 50)));
        harness.lastAssignment = Optional.of(new LobbyAssignmentDiagnosticsSnapshot(
                1L,
                "player-id",
                "Player",
                LobbyAssignmentStatus.SUCCESS,
                true,
                "ready",
                "SUCCESS",
                "ready",
                "least-live-players,below-soft-capacity",
                1,
                List.of("ready:LOADED:1/1/50:accepting=true")
        ));

        harness.run("debug", "lobby");

        assertTrue(harness.outputContains("Назначение: последнее <white>SUCCESS"));
        assertTrue(harness.outputContains("игрок <white>Player/player-id"));
        assertTrue(harness.outputContains("выбран <white>ready"));
        assertTrue(harness.outputContains("Кандидаты назначения: <white>ready:LOADED:1/1/50:accepting=true"));
    }

    @Test
    void deniesSenderWithoutConfiguredPermission() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true), List.of());

        harness.command.onCommand(sender(false), null, "hubcore", new String[]{"debug", "lobby"});

        assertEquals(List.of(MessageKey.GENERAL_NO_PERMISSION), harness.messenger.keys);
        assertFalse(harness.outputContains("Диагностика распределения лобби"));
    }

    @Test
    void consoleSenderCanRunDebugCommand() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true), List.of());

        harness.command.onCommand(sender(true), null, "hubcore", new String[]{"debug", "lobby"});

        assertFalse(harness.messenger.configuredMessages.isEmpty());
    }

    @Test
    void tabCompletesDebugAndLobby() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true), List.of());

        assertTrue(harness.command.onTabComplete(sender(true), null, "hubcore", new String[]{"d"})
                .contains("debug"));
        assertEquals(List.of("lobby"),
                harness.command.onTabComplete(sender(true), null, "hubcore", new String[]{"debug", "l"}));
        assertTrue(harness.command.onTabComplete(sender(false), null, "hubcore", new String[]{"d"}).isEmpty());
    }

    @Test
    void lobbyDebugAliasWorksForFlatCommandSystems() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true), List.of());

        harness.run("lobby-debug");

        assertTrue(harness.outputContains("Диагностика распределения лобби"));
    }

    @Test
    void lobbyWorldStatusUsesReadOnlyDiagnostics() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true), List.of());

        harness.run("lobbyworld", "status");

        assertTrue(harness.outputContains("Диагностика распределения лобби"));
    }

    @Test
    void lobbyWorldTpTeleportsPlayerToRegisteredLoadedLobbyWorld() {
        World world = world("tntrun-lobby-1");
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true),
                List.of(candidate("tntrun-lobby-1", world, LobbyWorldState.LOADED, true, 1, 50)));

        harness.command.onCommand(playerSender(true), null, "hubcore",
                new String[]{"lobbyworld", "tp", "tntrun-lobby-1"});

        assertEquals(1, harness.teleportCalls.get());
        assertTrue(harness.outputContains("Телепортируем в лобби-мир <yellow>tntrun-lobby-1"));
        assertTrue(harness.outputContains("Вы телепортированы в лобби-мир <yellow>tntrun-lobby-1"));
    }

    @Test
    void lobbyWorldTpRejectsConsoleSender() {
        World world = world("tntrun-lobby-1");
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true),
                List.of(candidate("tntrun-lobby-1", world, LobbyWorldState.LOADED, true, 1, 50)));

        harness.run("lobbyworld", "tp", "tntrun-lobby-1");

        assertEquals(List.of(MessageKey.GENERAL_PLAYER_ONLY), harness.messenger.keys);
        assertEquals(0, harness.teleportCalls.get());
    }

    @Test
    void lobbyWorldTpRejectsUnregisteredWorld() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true), List.of());

        harness.command.onCommand(playerSender(true), null, "hubcore",
                new String[]{"lobbyworld", "tp", "unknown-lobby"});

        assertTrue(harness.outputContains("не зарегистрирован"));
        assertEquals(0, harness.teleportCalls.get());
    }

    @Test
    void lobbyWorldTpRejectsUnloadedWorld() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true),
                List.of(candidate("tntrun-lobby-1", null, LobbyWorldState.UNLOADED, true, 0, 50)));

        harness.command.onCommand(playerSender(true), null, "hubcore",
                new String[]{"lobbyworld", "tp", "tntrun-lobby-1"});

        assertTrue(harness.outputContains("не загружен"));
        assertEquals(0, harness.teleportCalls.get());
    }

    @Test
    void lobbyWorldTpRejectsNonTeleportableRuntimeStates() {
        for (LobbyWorldState state : List.of(
                LobbyWorldState.MISSING,
                LobbyWorldState.FOLDER_MISSING,
                LobbyWorldState.UNLOADED,
                LobbyWorldState.LOAD_FAILED,
                LobbyWorldState.DISABLED,
                LobbyWorldState.FAILED
        )) {
            Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true),
                    List.of(candidate("tntrun-lobby-1", null, state, true, 0, 50)));

            harness.command.onCommand(playerSender(true), null, "hubcore",
                    new String[]{"lobbyworld", "tp", "tntrun-lobby-1"});

            assertTrue(harness.outputContains("не загружен"));
            assertEquals(0, harness.teleportCalls.get(), state.name());
        }
    }

    @Test
    void lobbyWorldTpAllowsDrainingAndSpawnInvalidWorldsForAdminInspection() {
        World world = world("tntrun-lobby");
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true), List.of(
                candidate("tntrun-lobby-draining", world, LobbyWorldState.DRAINING, false, 3, 50),
                candidate("tntrun-lobby-spawn-invalid", world, LobbyWorldState.SPAWN_INVALID, true, 1, 50)
        ));

        harness.command.onCommand(playerSender(true), null, "hubcore",
                new String[]{"lobbyworld", "tp", "tntrun-lobby-draining"});
        harness.command.onCommand(playerSender(true), null, "hubcore",
                new String[]{"lobbyworld", "tp", "tntrun-lobby-spawn-invalid"});

        assertEquals(2, harness.teleportCalls.get());
        assertTrue(harness.outputContains("Вы телепортированы в лобби-мир <yellow>tntrun-lobby-draining"));
        assertTrue(harness.outputContains("Вы телепортированы в лобби-мир <yellow>tntrun-lobby-spawn-invalid"));
    }

    @Test
    void lobbyWorldLoadAndDrainRunAdminOperations() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true), List.of());

        harness.run("lobbyworld", "load", "tntrun-lobby-1");
        harness.run("lobbyworld", "drain", "tntrun-lobby-1");

        assertEquals(1, harness.loadCalls.get());
        assertEquals(1, harness.drainCalls.get());
        assertEquals(1, harness.protectionApplyCalls.get());
        assertTrue(harness.outputContains("Операция load"));
        assertTrue(harness.outputContains("Операция drain"));
    }

    @Test
    void lobbyWorldCreateCommandIsRemoved() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true), List.of());

        harness.run("lobbyworld", "create", "tntrun-lobby", "tntrun-lobby-4");

        assertTrue(harness.outputContains("lobbyworld create удалена"));
    }

    @Test
    void tabCompletesLobbyWorldCommands() {
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true), List.of());

        assertTrue(harness.command.onTabComplete(sender(true), null, "hubcore", new String[]{"l"})
                .contains("lobbyworld"));
        assertEquals(List.of("load"),
                harness.command.onTabComplete(sender(true), null, "hubcore", new String[]{"lobbyworld", "lo"}));
        assertEquals(List.of("tntrun-lobby-1"),
                harness.command.onTabComplete(sender(true), null, "hubcore",
                        new String[]{"lobbyworld", "load", "tn"}));
        assertTrue(harness.command.onTabComplete(sender(true), null, "hubcore",
                new String[]{"lobbyworld", "create", "tn"}).isEmpty());
        assertTrue(harness.command.onTabComplete(sender(true), null, "hubcore",
                new String[]{"lobbyworld", "create", "tntrun-lobby", "tn"}).isEmpty());
        assertEquals(List.of("drain"),
                harness.command.onTabComplete(sender(true), null, "hubcore",
                        new String[]{"lobbyworld", "dr"}));
    }

    @Test
    void tabCompletesLobbyWorldTpWithLoadedWorldsOnly() {
        World world = world("tntrun-lobby-1");
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true), List.of(
                candidate("tntrun-lobby-1", world, LobbyWorldState.LOADED, true, 1, 50),
                candidate("tntrun-lobby-2", null, LobbyWorldState.UNLOADED, true, 0, 50)
        ));

        assertEquals(List.of("tp"),
                harness.command.onTabComplete(sender(true), null, "hubcore",
                        new String[]{"lobbyworld", "t"}));
        assertEquals(List.of("tntrun-lobby-1"),
                harness.command.onTabComplete(sender(true), null, "hubcore",
                        new String[]{"lobbyworld", "tp", "tn"}));
    }

    @Test
    void tabCompletesLobbyWorldOperationsByRuntimeState() {
        World world = world("tntrun-lobby");
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true), List.of(
                candidate("tntrun-lobby-loaded", world, LobbyWorldState.LOADED, true, 1, 50),
                candidate("tntrun-lobby-draining", world, LobbyWorldState.DRAINING, false, 1, 50),
                candidate("tntrun-lobby-spawn-invalid", world, LobbyWorldState.SPAWN_INVALID, true, 1, 50),
                candidate("tntrun-lobby-unloaded", null, LobbyWorldState.UNLOADED, true, 0, 50),
                candidate("tntrun-lobby-load-failed", null, LobbyWorldState.LOAD_FAILED, true, 0, 50),
                candidate("tntrun-lobby-folder-missing", null, LobbyWorldState.FOLDER_MISSING, true, 0, 50),
                candidate("tntrun-lobby-disabled", null, LobbyWorldState.DISABLED, true, 0, 50)
        ));

        assertEquals(List.of("tntrun-lobby-unloaded", "tntrun-lobby-load-failed"),
                harness.command.onTabComplete(sender(true), null, "hubcore",
                        new String[]{"lobbyworld", "load", "tn"}));
        assertEquals(List.of("tntrun-lobby-loaded"),
                harness.command.onTabComplete(sender(true), null, "hubcore",
                        new String[]{"lobbyworld", "drain", "tn"}));
        assertEquals(List.of("tntrun-lobby-loaded", "tntrun-lobby-draining", "tntrun-lobby-spawn-invalid"),
                harness.command.onTabComplete(sender(true), null, "hubcore",
                        new String[]{"lobbyworld", "tp", "tn"}));
    }

    @Test
    void tabCompletePrefixMatchingIsCaseInsensitive() {
        World world = world("tntrun-lobby-1");
        Harness harness = new Harness(runtime(ServerRole.MODE_LOBBY, true),
                List.of(candidate("TnTRun-Lobby-1", world, LobbyWorldState.LOADED, true, 1, 50)));

        assertEquals(List.of("lobbyworld"),
                harness.command.onTabComplete(sender(true), null, "hubcore", new String[]{"LOBBYW"}));
        assertEquals(List.of("TnTRun-Lobby-1"),
                harness.command.onTabComplete(sender(true), null, "hubcore",
                        new String[]{"lobbyworld", "tp", "tntrun"}));
    }

    private static final class Harness {
        private final RuntimeConfig runtimeConfig;
        private final List<LobbyWorldCandidate> candidates;
        private final FakeMessenger messenger = new FakeMessenger();
        private SpawnDebugStatus spawnStatus = new SpawnDebugStatus(false, SpawnDebugSource.UNAVAILABLE);
        private long successfulReloads;
        private long failedReloads;
        private ReloadStatus lastReloadStatus = ReloadStatus.NEVER;
        private Optional<LobbyAssignmentDiagnosticsSnapshot> lastAssignment = Optional.empty();
        private final AtomicInteger loadCalls = new AtomicInteger();
        private final AtomicInteger drainCalls = new AtomicInteger();
        private final AtomicInteger protectionApplyCalls = new AtomicInteger();
        private final AtomicInteger teleportCalls = new AtomicInteger();
        private final HubCoreCommand command;

        Harness(RuntimeConfig runtimeConfig, List<LobbyWorldCandidate> candidates) {
            this.runtimeConfig = runtimeConfig;
            this.candidates = candidates;
            Supplier<ConfigReloadResult> reload = () -> ConfigReloadResult.success(runtimeConfig, 1L);
            LobbyDebugDiagnostics diagnostics = new LobbyDebugDiagnostics(
                    () -> this.runtimeConfig,
                    () -> this.candidates,
                    (spawnId, world) -> spawnStatus,
                    () -> successfulReloads,
                    () -> failedReloads,
                    () -> lastReloadStatus,
                    () -> lastAssignment
            );
            this.command = new HubCoreCommand(null, () -> this.runtimeConfig, reload, messenger,
                    null, null, null, diagnostics, () -> this.candidates,
                    worldName -> {
                        loadCalls.incrementAndGet();
                        return new LobbyWorldOperationResult(LobbyWorldOperationStatus.SUCCESS, worldName,
                                LobbyWorldState.LOADED, "loaded");
                    },
                    worldName -> {
                        drainCalls.incrementAndGet();
                        return new LobbyWorldOperationResult(LobbyWorldOperationStatus.SUCCESS, worldName,
                                LobbyWorldState.DRAINING, "drained");
                    },
                    protectionApplyCalls::incrementAndGet,
                    (spawnId, world) -> new Location(world, 0.5, 80.0, 0.5),
                    (player, location) -> {
                        teleportCalls.incrementAndGet();
                        return CompletableFuture.completedFuture(true);
                    });
        }

        void run(String... args) {
            command.onCommand(sender(true), null, "hubcore", args);
        }

        boolean outputContains(String text) {
            return messenger.configuredMessages.stream().anyMatch(line -> line.contains(text));
        }

        String line(String worldName) {
            return messenger.configuredMessages.stream()
                    .filter(message -> message.contains("<yellow>" + worldName + "</yellow>"))
                    .findFirst()
                    .orElseThrow();
        }
    }

    private static final class FakeMessenger implements HubCoreMessenger {
        private final List<MessageKey> keys = new ArrayList<>();
        private final List<String> configuredMessages = new ArrayList<>();
        private static final Map<MessageKey, String> MESSAGES = Map.ofEntries(
                Map.entry(MessageKey.STATUS_ENABLED, "<green>включено"),
                Map.entry(MessageKey.STATUS_DISABLED, "<red>выключено"),
                Map.entry(MessageKey.VALUE_NONE, "нет"),
                Map.entry(MessageKey.VALUE_NEVER, "никогда"),
                Map.entry(MessageKey.VALUE_EMPTY, "пусто"),
                Map.entry(MessageKey.VALUE_YES, "да"),
                Map.entry(MessageKey.VALUE_NO, "нет"),
                Map.entry(MessageKey.VALUE_UNKNOWN, "неизвестно"),
                Map.entry(MessageKey.VALUE_NOT_APPLICABLE, "н/д"),
                Map.entry(MessageKey.VALUE_REASON_DISABLED, "выключен"),
                Map.entry(MessageKey.VALUE_REASON_MISSING, "не найден"),
                Map.entry(MessageKey.VALUE_REASON_FOLDER_MISSING, "папка отсутствует"),
                Map.entry(MessageKey.VALUE_REASON_NOT_LOADED, "не загружен"),
                Map.entry(MessageKey.VALUE_REASON_LOAD_FAILED, "ошибка загрузки"),
                Map.entry(MessageKey.VALUE_REASON_SPAWN_INVALID, "спавн некорректен"),
                Map.entry(MessageKey.VALUE_REASON_FAILED, "ошибка"),
                Map.entry(MessageKey.VALUE_REASON_DRAINING, "закрывается"),
                Map.entry(MessageKey.VALUE_REASON_WORLD_NOT_LOADED, "мир не загружен"),
                Map.entry(MessageKey.VALUE_REASON_NOT_ACCEPTING, "не принимает игроков"),
                Map.entry(MessageKey.VALUE_REASON_FULL, "заполнен"),
                Map.entry(MessageKey.VALUE_REASON_READY, "готов"),
                Map.entry(MessageKey.VALUE_REASON_LEAST_LIVE_BELOW_SOFT,
                        "меньше всего онлайн, ниже мягкого лимита"),
                Map.entry(MessageKey.HUBCORE_LOBBY_DEBUG_HEADER,
                        "<dark_gray>----- <aqua><bold>Диагностика распределения лобби</bold></aqua> <dark_gray>-----"),
                Map.entry(MessageKey.HUBCORE_LOBBY_DEBUG_SERVER,
                        "<gray>Сервер: роль <white><role></white><dark_gray>,</dark_gray> mode-id <white><mode_id></white>"),
                Map.entry(MessageKey.HUBCORE_LOBBY_DEBUG_DISTRIBUTION,
                        "<gray>Распределение: <status> <dark_gray>(стратегия <white><strategy></white><dark_gray>,</dark_gray> по умолчанию <white><default_world></white>)"),
                Map.entry(MessageKey.HUBCORE_LOBBY_DEBUG_REGISTRY,
                        "<gray>Реестр: кандидаты <white><count></white><dark_gray>,</dark_gray> состояния <white><states></white>"),
                Map.entry(MessageKey.HUBCORE_LOBBY_DEBUG_RELOAD,
                        "<gray>Перезагрузка: последняя <white><last></white><dark_gray>,</dark_gray> успешно <white><successes></white><dark_gray>,</dark_gray> ошибок <white><failures></white>"),
                Map.entry(MessageKey.HUBCORE_LOBBY_DEBUG_WORLDS_EMPTY,
                        "<gray>Миры: <white>нет</white>"),
                Map.entry(MessageKey.HUBCORE_LOBBY_DEBUG_WORLDS_HEADER,
                        "<gray>Миры:"),
                Map.entry(MessageKey.HUBCORE_LOBBY_DEBUG_WORLD_LINE,
                        "<gray>- <yellow><world_name></yellow><gray>: состояние <white><state></white><dark_gray>,</dark_gray> игроки snapshot/live <white><players>/<live_players>/<capacity></white><dark_gray>,</dark_gray> мягкий лимит <white><soft_capacity></white><dark_gray>,</dark_gray> принимает <white><accepting></white><dark_gray>,</dark_gray> spawn-id <white><spawn_id></white><dark_gray>,</dark_gray> доступен <white><available></white><dark_gray>,</dark_gray> причина <white><reason></white><dark_gray>,</dark_gray> спавн мира <white><per_world_spawn></white><dark_gray>,</dark_gray> источник спавна <white><spawn_source></white>"),
                Map.entry(MessageKey.HUBCORE_LOBBY_DEBUG_ASSIGNMENT_EMPTY,
                        "<gray>Назначение: последнее <white>нет</white>"),
                Map.entry(MessageKey.HUBCORE_LOBBY_DEBUG_ASSIGNMENT,
                        "<gray>Назначение: последнее <white><status></white><dark_gray>,</dark_gray> игрок <white><player></white><dark_gray>,</dark_gray> мир <white><world_name></white><dark_gray>,</dark_gray> выбран <white><selected></white><dark_gray>,</dark_gray> онлайн <white><live_players></white><dark_gray>,</dark_gray> причина <white><reason></white><dark_gray>,</dark_gray> время <white><time></white>"),
                Map.entry(MessageKey.HUBCORE_LOBBY_DEBUG_ASSIGNMENT_CANDIDATES,
                        "<gray>Кандидаты назначения: <white><candidates></white>"),
                Map.entry(MessageKey.HUBCORE_LOBBYWORLD_CREATE_REMOVED,
                        "<red>/hubcore lobbyworld create удалена. Подготовьте lobby worlds перед запуском сервера."),
                Map.entry(MessageKey.HUBCORE_LOBBYWORLD_NOT_REGISTERED,
                        "<red>Лобби-мир <yellow><world_name></yellow> не зарегистрирован."),
                Map.entry(MessageKey.HUBCORE_LOBBYWORLD_NOT_LOADED,
                        "<red>Лобби-мир <yellow><world_name></yellow> не загружен: <yellow><state></yellow>."),
                Map.entry(MessageKey.HUBCORE_LOBBYWORLD_TELEPORT_START,
                        "<gray>Телепортируем в лобби-мир <yellow><world_name></yellow>..."),
                Map.entry(MessageKey.HUBCORE_LOBBYWORLD_TELEPORT_SUCCESS,
                        "<green>Вы телепортированы в лобби-мир <yellow><world_name></yellow>."),
                Map.entry(MessageKey.HUBCORE_LOBBYWORLD_OPERATION_RESULT,
                        "<status_color>Операция <action> для лобби-мира <yellow><world_name></yellow>: <status> <dark_gray>(состояние <white><state></white>, причина <white><reason></white>)")
        );

        @Override
        public void send(CommandSender target, MessageKey key) {
            keys.add(key);
            configuredMessages.add(raw(key));
        }

        @Override
        public void send(CommandSender target, MessageKey key, Map<String, String> placeholders) {
            keys.add(key);
            configuredMessages.add(render(raw(key), placeholders));
        }

        @Override
        public String raw(MessageKey key) {
            return MESSAGES.getOrDefault(key, key.path());
        }

        private String render(String template, Map<String, String> placeholders) {
            String rendered = template;
            for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                rendered = rendered.replace("<" + entry.getKey() + ">", entry.getValue());
            }
            return rendered;
        }
    }

    private RuntimeConfig runtime(ServerRole role, boolean distributionEnabled) {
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

    private LobbyWorldCandidate candidate(String name, World world, LobbyWorldState state,
                                          boolean acceptingNewPlayers, int currentPlayers, int capacity) {
        return new LobbyWorldCandidate(name, world, state, acceptingNewPlayers, capacity, Math.max(0, capacity - 10),
                name, currentPlayers);
    }

    private static CommandSender sender(boolean permitted) {
        return (CommandSender) Proxy.newProxyInstance(
                CommandSender.class.getClassLoader(),
                new Class<?>[]{CommandSender.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "hasPermission" -> permitted;
                    case "getName", "toString" -> "CONSOLE";
                    case "sendMessage" -> null;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                }
        );
    }

    private static Player playerSender(boolean permitted) {
        return (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(),
                new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "hasPermission" -> permitted;
                    case "isOnline" -> true;
                    case "getName", "toString" -> "Player";
                    case "sendMessage" -> null;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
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
