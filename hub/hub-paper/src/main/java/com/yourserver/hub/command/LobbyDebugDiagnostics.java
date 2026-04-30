package com.yourserver.hub.command;

import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.LobbyDistributionSettings;
import com.yourserver.hub.config.model.RuntimeConfig;
import com.yourserver.hub.lobby.LobbyAssignmentDiagnosticsSnapshot;
import com.yourserver.hub.lobby.LobbyAssignmentTelemetry;
import com.yourserver.hub.lobby.LobbyWorldCandidate;
import com.yourserver.hub.lobby.LobbyWorldRegistry;
import com.yourserver.hub.lobby.LobbyWorldState;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.message.MessagePlaceholders;
import com.yourserver.hub.reload.ReloadReconciliationService;
import com.yourserver.hub.reload.ReloadStatus;
import com.yourserver.hub.spawn.SpawnDebugStatus;
import com.yourserver.hub.spawn.SpawnService;
import org.bukkit.World;
import org.bukkit.command.CommandSender;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

final class LobbyDebugDiagnostics {
    private final Supplier<RuntimeConfig> runtimeConfigSupplier;
    private final Supplier<List<LobbyWorldCandidate>> candidatesSupplier;
    private final BiFunction<String, World, SpawnDebugStatus> spawnDebugResolver;
    private final LongSupplier successfulReloadCount;
    private final LongSupplier failedReloadCount;
    private final Supplier<ReloadStatus> lastReloadStatus;
    private final Supplier<Optional<LobbyAssignmentDiagnosticsSnapshot>> lastAssignmentSupplier;

    static LobbyDebugDiagnostics fromServices(ConfigService configService, LobbyWorldRegistry lobbyWorldRegistry,
                                              SpawnService spawnService,
                                              ReloadReconciliationService reloadReconciliationService,
                                              LobbyAssignmentTelemetry assignmentTelemetry) {
        return new LobbyDebugDiagnostics(
                Objects.requireNonNull(configService, "configService")::current,
                Objects.requireNonNull(lobbyWorldRegistry, "lobbyWorldRegistry")::candidates,
                Objects.requireNonNull(spawnService, "spawnService")::debugSpawn,
                Objects.requireNonNull(reloadReconciliationService, "reloadReconciliationService")
                        ::successfulReloadCount,
                reloadReconciliationService::failedReloadCount,
                reloadReconciliationService::lastReloadStatus,
                Objects.requireNonNull(assignmentTelemetry, "assignmentTelemetry")::lastAssignment
        );
    }

    LobbyDebugDiagnostics(Supplier<RuntimeConfig> runtimeConfigSupplier,
                          Supplier<List<LobbyWorldCandidate>> candidatesSupplier,
                          BiFunction<String, World, SpawnDebugStatus> spawnDebugResolver,
                          LongSupplier successfulReloadCount,
                          LongSupplier failedReloadCount,
                          Supplier<ReloadStatus> lastReloadStatus) {
        this(runtimeConfigSupplier, candidatesSupplier, spawnDebugResolver, successfulReloadCount, failedReloadCount,
                lastReloadStatus, Optional::empty);
    }

    LobbyDebugDiagnostics(Supplier<RuntimeConfig> runtimeConfigSupplier,
                          Supplier<List<LobbyWorldCandidate>> candidatesSupplier,
                          BiFunction<String, World, SpawnDebugStatus> spawnDebugResolver,
                          LongSupplier successfulReloadCount,
                          LongSupplier failedReloadCount,
                          Supplier<ReloadStatus> lastReloadStatus,
                          Supplier<Optional<LobbyAssignmentDiagnosticsSnapshot>> lastAssignmentSupplier) {
        this.runtimeConfigSupplier = Objects.requireNonNull(runtimeConfigSupplier, "runtimeConfigSupplier");
        this.candidatesSupplier = Objects.requireNonNull(candidatesSupplier, "candidatesSupplier");
        this.spawnDebugResolver = Objects.requireNonNull(spawnDebugResolver, "spawnDebugResolver");
        this.successfulReloadCount = Objects.requireNonNull(successfulReloadCount, "successfulReloadCount");
        this.failedReloadCount = Objects.requireNonNull(failedReloadCount, "failedReloadCount");
        this.lastReloadStatus = Objects.requireNonNull(lastReloadStatus, "lastReloadStatus");
        this.lastAssignmentSupplier = Objects.requireNonNull(lastAssignmentSupplier, "lastAssignmentSupplier");
    }

    void send(CommandSender sender, HubCoreMessenger messenger) {
        RuntimeConfig runtimeConfig = runtimeConfigSupplier.get();
        LobbyDistributionSettings distribution = runtimeConfig.lobbyDistribution();
        List<LobbyWorldCandidate> candidates = List.copyOf(candidatesSupplier.get());
        EnumMap<LobbyWorldState, Integer> stateCounts = stateCounts(candidates);

        messenger.send(sender, MessageKey.HUBCORE_LOBBY_DEBUG_HEADER);
        messenger.send(sender, MessageKey.HUBCORE_LOBBY_DEBUG_SERVER, Map.of(
                MessagePlaceholders.ROLE, runtimeConfig.server().role().name(),
                MessagePlaceholders.MODE_ID, blank(messenger, runtimeConfig.server().modeId())
        ));
        messenger.send(sender, MessageKey.HUBCORE_LOBBY_DEBUG_DISTRIBUTION, Map.of(
                MessagePlaceholders.STATUS, enabledLabel(messenger, distribution.enabled()),
                MessagePlaceholders.STRATEGY, distribution.strategy().name().toLowerCase(Locale.ROOT),
                MessagePlaceholders.DEFAULT_WORLD, blank(messenger, distribution.defaultWorld())
        ));
        messenger.send(sender, MessageKey.HUBCORE_LOBBY_DEBUG_REGISTRY, Map.of(
                MessagePlaceholders.COUNT, Integer.toString(candidates.size()),
                MessagePlaceholders.STATES, formatStateCounts(messenger, stateCounts)
        ));
        messenger.send(sender, MessageKey.HUBCORE_LOBBY_DEBUG_RELOAD, Map.of(
                MessagePlaceholders.LAST, lastReloadStatus.get().name(),
                MessagePlaceholders.SUCCESSES, Long.toString(successfulReloadCount.getAsLong()),
                MessagePlaceholders.FAILURES, Long.toString(failedReloadCount.getAsLong())
        ));
        sendLastAssignment(sender, messenger);

        if (candidates.isEmpty()) {
            messenger.send(sender, MessageKey.HUBCORE_LOBBY_DEBUG_WORLDS_EMPTY);
            return;
        }

        messenger.send(sender, MessageKey.HUBCORE_LOBBY_DEBUG_WORLDS_HEADER);
        for (LobbyWorldCandidate candidate : candidates) {
            Availability availability = availability(messenger, candidate);
            SpawnDebugStatus spawn = spawnDebugResolver.apply(candidate.spawnId(), candidate.world());
            messenger.send(sender, MessageKey.HUBCORE_LOBBY_DEBUG_WORLD_LINE,
                    candidatePlaceholders(messenger, candidate, availability, spawn));
        }
    }

    private Availability availability(HubCoreMessenger messenger, LobbyWorldCandidate candidate) {
        int livePlayers = livePlayers(candidate);
        if (candidate.state() == LobbyWorldState.DISABLED) {
            return new Availability(false, messenger.raw(MessageKey.VALUE_REASON_DISABLED));
        }
        if (candidate.state() == LobbyWorldState.MISSING) {
            return new Availability(false, messenger.raw(MessageKey.VALUE_REASON_MISSING));
        }
        if (candidate.state() == LobbyWorldState.FOLDER_MISSING) {
            return new Availability(false, messenger.raw(MessageKey.VALUE_REASON_FOLDER_MISSING));
        }
        if (candidate.state() == LobbyWorldState.UNLOADED) {
            return new Availability(false, messenger.raw(MessageKey.VALUE_REASON_NOT_LOADED));
        }
        if (candidate.state() == LobbyWorldState.LOAD_FAILED) {
            return new Availability(false, messenger.raw(MessageKey.VALUE_REASON_LOAD_FAILED));
        }
        if (candidate.state() == LobbyWorldState.SPAWN_INVALID) {
            return new Availability(false, messenger.raw(MessageKey.VALUE_REASON_SPAWN_INVALID));
        }
        if (candidate.state() == LobbyWorldState.FAILED) {
            return new Availability(false, messenger.raw(MessageKey.VALUE_REASON_FAILED));
        }
        if (candidate.state() == LobbyWorldState.DRAINING) {
            return new Availability(false, messenger.raw(MessageKey.VALUE_REASON_DRAINING));
        }
        if (candidate.state() != LobbyWorldState.LOADED) {
            return new Availability(false, messenger.raw(MessageKey.VALUE_REASON_NOT_LOADED));
        }
        if (candidate.world() == null) {
            return new Availability(false, messenger.raw(MessageKey.VALUE_REASON_WORLD_NOT_LOADED));
        }
        if (!candidate.acceptingNewPlayers()) {
            return new Availability(false, messenger.raw(MessageKey.VALUE_REASON_NOT_ACCEPTING));
        }
        if (livePlayers >= candidate.capacity()) {
            return new Availability(false, messenger.raw(MessageKey.VALUE_REASON_FULL));
        }
        return new Availability(true, messenger.raw(MessageKey.VALUE_REASON_READY));
    }

    private Map<String, String> candidatePlaceholders(HubCoreMessenger messenger, LobbyWorldCandidate candidate,
                                                       Availability availability, SpawnDebugStatus spawn) {
        int livePlayers = livePlayers(candidate);
        return Map.ofEntries(
                Map.entry(MessagePlaceholders.WORLD_NAME, candidate.name()),
                Map.entry(MessagePlaceholders.STATE, candidate.state().name()),
                Map.entry(MessagePlaceholders.PLAYERS, Integer.toString(candidate.currentPlayers())),
                Map.entry(MessagePlaceholders.LIVE_PLAYERS, Integer.toString(livePlayers)),
                Map.entry(MessagePlaceholders.CAPACITY, Integer.toString(candidate.capacity())),
                Map.entry(MessagePlaceholders.SOFT_CAPACITY, Integer.toString(candidate.softCapacity())),
                Map.entry(MessagePlaceholders.ACCEPTING, yesNo(messenger, candidate.acceptingNewPlayers())),
                Map.entry(MessagePlaceholders.SPAWN_ID, blank(messenger, candidate.spawnId())),
                Map.entry(MessagePlaceholders.AVAILABLE, yesNo(messenger, availability.available())),
                Map.entry(MessagePlaceholders.REASON, availability.reason()),
                Map.entry(MessagePlaceholders.PER_WORLD_SPAWN, yesNo(messenger, spawn.perWorldSpawnExists())),
                Map.entry(MessagePlaceholders.SPAWN_SOURCE, spawn.resolvedSource().name())
        );
    }

    private void sendLastAssignment(CommandSender sender, HubCoreMessenger messenger) {
        Optional<LobbyAssignmentDiagnosticsSnapshot> assignment = lastAssignmentSupplier.get();
        if (assignment.isEmpty()) {
            messenger.send(sender, MessageKey.HUBCORE_LOBBY_DEBUG_ASSIGNMENT_EMPTY);
            return;
        }

        LobbyAssignmentDiagnosticsSnapshot snapshot = assignment.get();
        messenger.send(sender, MessageKey.HUBCORE_LOBBY_DEBUG_ASSIGNMENT, Map.ofEntries(
                Map.entry(MessagePlaceholders.STATUS, snapshot.status().name()),
                Map.entry(MessagePlaceholders.PLAYER, playerLabel(messenger, snapshot)),
                Map.entry(MessagePlaceholders.WORLD_NAME, blank(messenger, snapshot.worldName())),
                Map.entry(MessagePlaceholders.SELECTED, blank(messenger, snapshot.selectedWorld())),
                Map.entry(MessagePlaceholders.LIVE_PLAYERS, formatLivePlayers(messenger, snapshot.selectedLivePlayers())),
                Map.entry(MessagePlaceholders.REASON, assignmentReason(messenger, snapshot)),
                Map.entry(MessagePlaceholders.TIME, formatMillis(messenger, snapshot.recordedAtMillis()))
        ));
        if (!snapshot.candidates().isEmpty()) {
            messenger.send(sender, MessageKey.HUBCORE_LOBBY_DEBUG_ASSIGNMENT_CANDIDATES,
                    Map.of(MessagePlaceholders.CANDIDATES,
                            stripMiniMessageTokens(String.join(", ", snapshot.candidates()))));
        }
    }

    private int livePlayers(LobbyWorldCandidate candidate) {
        World world = candidate.world();
        if (world == null) {
            return candidate.currentPlayers();
        }
        try {
            return world.getPlayers().size();
        } catch (RuntimeException exception) {
            return candidate.currentPlayers();
        }
    }

    private EnumMap<LobbyWorldState, Integer> stateCounts(List<LobbyWorldCandidate> candidates) {
        EnumMap<LobbyWorldState, Integer> counts = new EnumMap<>(LobbyWorldState.class);
        for (LobbyWorldCandidate candidate : candidates) {
            counts.merge(candidate.state(), 1, Integer::sum);
        }
        return counts;
    }

    private String formatStateCounts(HubCoreMessenger messenger, EnumMap<LobbyWorldState, Integer> stateCounts) {
        if (stateCounts.isEmpty()) {
            return messenger.raw(MessageKey.VALUE_NONE);
        }
        StringBuilder formatted = new StringBuilder();
        for (LobbyWorldState state : LobbyWorldState.values()) {
            int count = stateCounts.getOrDefault(state, 0);
            if (count == 0) {
                continue;
            }
            if (!formatted.isEmpty()) {
                formatted.append(", ");
            }
            formatted.append(state).append("=").append(count);
        }
        return formatted.toString();
    }

    private String enabledLabel(HubCoreMessenger messenger, boolean enabled) {
        return messenger.raw(enabled ? MessageKey.STATUS_ENABLED : MessageKey.STATUS_DISABLED);
    }

    private String blank(HubCoreMessenger messenger, String value) {
        return value == null || value.isBlank() ? messenger.raw(MessageKey.VALUE_EMPTY) : value;
    }

    private String yesNo(HubCoreMessenger messenger, boolean value) {
        return messenger.raw(value ? MessageKey.VALUE_YES : MessageKey.VALUE_NO);
    }

    private String playerLabel(HubCoreMessenger messenger, LobbyAssignmentDiagnosticsSnapshot snapshot) {
        if (!snapshot.playerName().isBlank() && !snapshot.playerId().isBlank()) {
            return stripMiniMessageTokens(snapshot.playerName() + "/" + snapshot.playerId());
        }
        if (!snapshot.playerName().isBlank()) {
            return stripMiniMessageTokens(snapshot.playerName());
        }
        if (!snapshot.playerId().isBlank()) {
            return stripMiniMessageTokens(snapshot.playerId());
        }
        return messenger.raw(MessageKey.VALUE_EMPTY);
    }

    private String assignmentReason(HubCoreMessenger messenger, LobbyAssignmentDiagnosticsSnapshot snapshot) {
        String reason = snapshot.selectedReason().isBlank() ? snapshot.reason() : snapshot.selectedReason();
        return translateReason(messenger, reason);
    }

    private String formatLivePlayers(HubCoreMessenger messenger, int livePlayers) {
        return livePlayers < 0 ? messenger.raw(MessageKey.VALUE_NOT_APPLICABLE) : Integer.toString(livePlayers);
    }

    private String formatMillis(HubCoreMessenger messenger, long millis) {
        if (millis <= 0L) {
            return messenger.raw(MessageKey.VALUE_NEVER);
        }
        return DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(millis));
    }

    private String translateReason(HubCoreMessenger messenger, String reason) {
        if (reason == null || reason.isBlank()) {
            return messenger.raw(MessageKey.VALUE_EMPTY);
        }
        return switch (reason) {
            case "all-selected-candidates-full" -> messenger.raw(MessageKey.VALUE_REASON_ALL_FULL);
            case "no-available-candidate" -> messenger.raw(MessageKey.VALUE_REASON_NO_AVAILABLE_CANDIDATE);
            case "player-offline" -> messenger.raw(MessageKey.VALUE_REASON_PLAYER_OFFLINE);
            case "distribution-disabled" -> messenger.raw(MessageKey.VALUE_REASON_DISTRIBUTION_DISABLED);
            case "least-live-players,over-soft-capacity" -> messenger.raw(MessageKey.VALUE_REASON_LEAST_LIVE_OVER_SOFT);
            case "least-live-players,below-soft-capacity" -> messenger.raw(MessageKey.VALUE_REASON_LEAST_LIVE_BELOW_SOFT);
            default -> stripMiniMessageTokens(reason);
        };
    }

    private String stripMiniMessageTokens(String value) {
        return value.replace("<", "").replace(">", "");
    }

    private record Availability(boolean available, String reason) {
    }
}
