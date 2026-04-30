package com.yourserver.hub.lobby;

import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.LobbyDistributionSettings;
import com.yourserver.hub.config.model.LobbyDistributionStrategy;
import com.yourserver.hub.config.model.RuntimeConfig;
import com.yourserver.hub.config.model.ServerRole;
import com.yourserver.hub.spawn.SpawnService;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LobbyDistributionService {
    private final Supplier<RuntimeConfig> runtimeConfigSupplier;
    private final Supplier<List<LobbyWorldCandidate>> candidatesSupplier;
    private final LobbySpawnResolver spawnResolver;
    private final PlayerTeleporter playerTeleporter;
    private final BooleanSupplier mainThread;
    private final Logger logger;
    private final LobbyAssignmentTelemetry telemetry;

    public LobbyDistributionService(JavaPlugin plugin, ConfigService configService, SpawnService spawnService,
                                    LobbyWorldRegistry lobbyWorldRegistry) {
        this(
                Objects.requireNonNull(configService, "configService")::current,
                Objects.requireNonNull(lobbyWorldRegistry, "lobbyWorldRegistry")::candidates,
                new SpawnServiceLobbySpawnResolver(spawnService),
                new AsyncPlayerTeleporter(),
                Bukkit::isPrimaryThread,
                Objects.requireNonNull(plugin, "plugin").getLogger(),
                new LobbyAssignmentTelemetry(20)
        );
    }

    LobbyDistributionService(Supplier<RuntimeConfig> runtimeConfigSupplier,
                             Supplier<List<LobbyWorldCandidate>> candidatesSupplier,
                             LobbySpawnResolver spawnResolver,
                             PlayerTeleporter playerTeleporter,
                             BooleanSupplier mainThread,
                             Logger logger) {
        this(runtimeConfigSupplier, candidatesSupplier, spawnResolver, playerTeleporter, mainThread, logger,
                new LobbyAssignmentTelemetry(20));
    }

    LobbyDistributionService(Supplier<RuntimeConfig> runtimeConfigSupplier,
                             Supplier<List<LobbyWorldCandidate>> candidatesSupplier,
                             LobbySpawnResolver spawnResolver,
                             PlayerTeleporter playerTeleporter,
                             BooleanSupplier mainThread,
                             Logger logger,
                             LobbyAssignmentTelemetry telemetry) {
        this.runtimeConfigSupplier = Objects.requireNonNull(runtimeConfigSupplier, "runtimeConfigSupplier");
        this.candidatesSupplier = Objects.requireNonNull(candidatesSupplier, "candidatesSupplier");
        this.spawnResolver = Objects.requireNonNull(spawnResolver, "spawnResolver");
        this.playerTeleporter = Objects.requireNonNull(playerTeleporter, "playerTeleporter");
        this.mainThread = Objects.requireNonNull(mainThread, "mainThread");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.telemetry = Objects.requireNonNull(telemetry, "telemetry");
    }

    public LobbyAssignmentTelemetry telemetry() {
        return telemetry;
    }

    // Main-thread only: reads Player/Bukkit world objects and starts Paper teleportAsync.
    public CompletableFuture<LobbyAssignmentResult> assignOnJoin(Player player) {
        if (!mainThread.getAsBoolean()) {
            return completed(player, LobbyAssignmentResult.failed(LobbyAssignmentStatus.FAILED, "NOT_MAIN_THREAD"),
                    List.of(), null, "not-main-thread", -1);
        }
        if (player == null || !player.isOnline()) {
            return completed(player, LobbyAssignmentResult.skipped(LobbyAssignmentStatus.PLAYER_OFFLINE,
                    "PLAYER_OFFLINE"), List.of(), null, "player-offline", -1);
        }

        RuntimeConfig runtimeConfig = runtimeConfigSupplier.get();
        if (runtimeConfig.server().role() != ServerRole.MODE_LOBBY) {
            return completed(player, LobbyAssignmentResult.skipped(
                    LobbyAssignmentStatus.SKIPPED_NOT_MODE_LOBBY, "SKIPPED_NOT_MODE_LOBBY"),
                    List.of(), null, "not-mode-lobby", -1);
        }

        LobbyDistributionSettings distribution = runtimeConfig.lobbyDistribution();
        if (!distribution.enabled()) {
            return completed(player, LobbyAssignmentResult.skipped(
                    LobbyAssignmentStatus.SKIPPED_DISABLED, "SKIPPED_DISABLED"),
                    List.of(), null, "distribution-disabled", -1);
        }
        if (distribution.strategy() != LobbyDistributionStrategy.LEAST_PLAYERS) {
            logger.warning("Unsupported lobby distribution strategy: " + distribution.strategy());
            return completed(player, LobbyAssignmentResult.failed(LobbyAssignmentStatus.UNSUPPORTED_STRATEGY,
                    "UNSUPPORTED_STRATEGY: " + distribution.strategy()),
                    List.of(), null, "unsupported-strategy", -1);
        }

        List<LobbyWorldCandidate> candidates = List.copyOf(candidatesSupplier.get());
        List<LobbyWorldCandidate> selected = select(candidates, distribution.strategy());
        if (selected.isEmpty()) {
            logger.warning("No available lobby world for mode " + distribution.modeId() + ".");
            return completed(player, LobbyAssignmentResult.failed(
                    LobbyAssignmentStatus.NO_AVAILABLE_LOBBY, "NO_AVAILABLE_LOBBY"),
                    candidates, null, "no-available-candidate", -1);
        }

        return teleportFirstAvailable(player, selected, 0);
    }

    private List<LobbyWorldCandidate> select(List<LobbyWorldCandidate> candidates, LobbyDistributionStrategy strategy) {
        return candidates.stream()
                .filter(this::available)
                .sorted(candidateComparator())
                .toList();
    }

    private boolean available(LobbyWorldCandidate candidate) {
        return candidate.state() == LobbyWorldState.LOADED
                && candidate.world() != null
                && candidate.acceptingNewPlayers()
                && livePlayerCount(candidate) < candidate.capacity();
    }

    private Comparator<LobbyWorldCandidate> candidateComparator() {
        return Comparator
                .comparing((LobbyWorldCandidate candidate) -> livePlayerCount(candidate) >= candidate.softCapacity())
                .thenComparingInt(this::livePlayerCount);
    }

    private CompletableFuture<LobbyAssignmentResult> teleportFirstAvailable(
            Player player,
            List<LobbyWorldCandidate> candidates,
            int index
    ) {
        if (index >= candidates.size()) {
            return completed(player, LobbyAssignmentResult.failed(
                    LobbyAssignmentStatus.NO_AVAILABLE_LOBBY, "NO_AVAILABLE_LOBBY"),
                    candidates, null, "all-selected-candidates-full", -1);
        }

        LobbyWorldCandidate candidate = candidates.get(index);
        if (livePlayerCountAtOrAboveCapacity(candidate)) {
            logger.warning("Lobby world '" + candidate.name()
                    + "' is full before teleport; trying next available candidate for player "
                    + player.getUniqueId() + ".");
            return teleportFirstAvailable(player, candidates, index + 1);
        }

        return teleport(player, candidates, candidate);
    }

    private CompletableFuture<LobbyAssignmentResult> teleport(Player player, List<LobbyWorldCandidate> candidates,
                                                              LobbyWorldCandidate candidate) {
        int selectedLivePlayers = livePlayerCount(candidate);
        String selectedReason = selectedReason(candidate, selectedLivePlayers);
        World world = candidate.world();
        if (world == null) {
            return completed(player, LobbyAssignmentResult.failed(candidate.name(),
                    LobbyAssignmentStatus.SPAWN_UNAVAILABLE, "SPAWN_UNAVAILABLE"),
                    candidates, candidate, selectedReason, selectedLivePlayers);
        }

        if (livePlayerCountAtOrAboveCapacity(candidate)) {
            logger.warning("Selected lobby world '" + candidate.name()
                    + "' is full before teleport; rejecting assignment for player " + player.getUniqueId() + ".");
            return completed(player, LobbyAssignmentResult.failed(candidate.name(),
                    LobbyAssignmentStatus.NO_AVAILABLE_LOBBY, "NO_AVAILABLE_LOBBY: target world full"),
                    candidates, candidate, selectedReason, selectedLivePlayers);
        }

        Location spawn;
        try {
            spawn = spawnResolver.spawn(world);
        } catch (RuntimeException exception) {
            logger.log(Level.SEVERE, "Could not resolve lobby spawn for '" + candidate.name()
                    + "' while assigning player " + player.getUniqueId() + ".", exception);
            return completed(player, LobbyAssignmentResult.failed(candidate.name(),
                    LobbyAssignmentStatus.SPAWN_UNAVAILABLE, "SPAWN_UNAVAILABLE"),
                    candidates, candidate, selectedReason, selectedLivePlayers);
        }

        if (spawn == null || spawn.getWorld() == null) {
            return completed(player, LobbyAssignmentResult.failed(candidate.name(),
                    LobbyAssignmentStatus.SPAWN_UNAVAILABLE, "SPAWN_UNAVAILABLE"),
                    candidates, candidate, selectedReason, selectedLivePlayers);
        }
        if (!sameWorld(spawn.getWorld(), world)) {
            logger.warning("Resolved lobby spawn for '" + candidate.name() + "' points to world '"
                    + spawn.getWorld().getName() + "' instead of '" + world.getName()
                    + "'; rejecting assignment for player " + player.getUniqueId() + ".");
            return completed(player, LobbyAssignmentResult.failed(candidate.name(),
                    LobbyAssignmentStatus.SPAWN_UNAVAILABLE, "SPAWN_WORLD_MISMATCH"),
                    candidates, candidate, selectedReason, selectedLivePlayers);
        }

        CompletableFuture<Boolean> teleportFuture;
        UUID playerId = player.getUniqueId();
        try {
            teleportFuture = playerTeleporter.teleport(player, spawn);
        } catch (RuntimeException exception) {
            logger.log(Level.WARNING, "Lobby teleport could not be started for player " + playerId
                    + " to '" + candidate.name() + "'.", exception);
            return completed(player, LobbyAssignmentResult.failed(candidate.name(),
                    LobbyAssignmentStatus.TELEPORT_FAILED, "TELEPORT_FAILED"),
                    candidates, candidate, selectedReason, selectedLivePlayers);
        }

        CompletableFuture<LobbyAssignmentResult> result = new CompletableFuture<>();
        teleportFuture.whenComplete((success, error) -> {
            if (error != null) {
                logger.log(Level.WARNING, "Lobby teleport failed for player " + playerId
                        + " to '" + candidate.name() + "'.", error);
                complete(result, player, LobbyAssignmentResult.failed(candidate.name(),
                                LobbyAssignmentStatus.TELEPORT_FAILED, "TELEPORT_FAILED"),
                        candidates, candidate, selectedReason, selectedLivePlayers);
                return;
            }
            if (!player.isOnline()) {
                complete(result, player, LobbyAssignmentResult.skipped(
                                LobbyAssignmentStatus.PLAYER_OFFLINE, "PLAYER_OFFLINE"),
                        candidates, candidate, selectedReason, selectedLivePlayers);
                return;
            }
            if (Boolean.TRUE.equals(success)) {
                complete(result, player, LobbyAssignmentResult.success(candidate.name()),
                        candidates, candidate, selectedReason, selectedLivePlayers);
                return;
            }
            complete(result, player, LobbyAssignmentResult.failed(candidate.name(),
                            LobbyAssignmentStatus.TELEPORT_FAILED, "TELEPORT_FAILED"),
                    candidates, candidate, selectedReason, selectedLivePlayers);
        });
        return result;
    }

    private boolean livePlayerCountAtOrAboveCapacity(LobbyWorldCandidate candidate) {
        return livePlayerCount(candidate) >= candidate.capacity();
    }

    private int livePlayerCount(LobbyWorldCandidate candidate) {
        try {
            World world = candidate.world();
            return world == null ? candidate.currentPlayers() : world.getPlayers().size();
        } catch (RuntimeException exception) {
            logger.log(Level.WARNING, "Could not verify live capacity for lobby world '"
                    + candidate.name() + "'; using registry snapshot.", exception);
            return candidate.currentPlayers();
        }
    }

    private boolean sameWorld(World actual, World expected) {
        return actual != null && expected != null && actual.getName().equals(expected.getName());
    }

    private CompletableFuture<LobbyAssignmentResult> completed(Player player, LobbyAssignmentResult result,
                                                              List<LobbyWorldCandidate> candidates,
                                                              LobbyWorldCandidate selected,
                                                              String selectedReason,
                                                              int selectedLivePlayers) {
        result = enrich(result, selected, selectedReason, selectedLivePlayers);
        record(player, result, candidates, selected, selectedReason, selectedLivePlayers);
        return CompletableFuture.completedFuture(result);
    }

    private void complete(CompletableFuture<LobbyAssignmentResult> future, Player player,
                          LobbyAssignmentResult result, List<LobbyWorldCandidate> candidates,
                          LobbyWorldCandidate selected, String selectedReason, int selectedLivePlayers) {
        result = enrich(result, selected, selectedReason, selectedLivePlayers);
        record(player, result, candidates, selected, selectedReason, selectedLivePlayers);
        future.complete(result);
    }

    private LobbyAssignmentResult enrich(LobbyAssignmentResult result, LobbyWorldCandidate selected,
                                         String selectedReason, int selectedLivePlayers) {
        return result.withDiagnostics(
                selectedReason,
                selectedLivePlayers,
                selected == null ? -1 : selected.capacity()
        );
    }

    private void record(Player player, LobbyAssignmentResult result, List<LobbyWorldCandidate> candidates,
                        LobbyWorldCandidate selected, String selectedReason, int selectedLivePlayers) {
        telemetry.record(new LobbyAssignmentDiagnosticsSnapshot(
                System.currentTimeMillis(),
                playerId(player),
                playerName(player),
                result.status(),
                result.success(),
                result.worldName(),
                result.reason(),
                selected == null ? "" : selected.name(),
                selectedReason,
                selectedLivePlayers,
                candidateSummaries(candidates)
        ));
    }

    private List<String> candidateSummaries(List<LobbyWorldCandidate> candidates) {
        List<String> summaries = new ArrayList<>();
        int limit = Math.min(candidates.size(), 12);
        for (int index = 0; index < limit; index++) {
            LobbyWorldCandidate candidate = candidates.get(index);
            summaries.add(candidate.name()
                    + ":" + candidate.state()
                    + ":" + candidate.currentPlayers()
                    + "/" + livePlayerCount(candidate)
                    + "/" + candidate.capacity()
                    + ":accepting=" + candidate.acceptingNewPlayers());
        }
        if (candidates.size() > limit) {
            summaries.add("...+" + (candidates.size() - limit));
        }
        return summaries;
    }

    private String selectedReason(LobbyWorldCandidate candidate, int livePlayers) {
        if (livePlayers >= candidate.softCapacity()) {
            return "least-live-players,over-soft-capacity";
        }
        return "least-live-players,below-soft-capacity";
    }

    private String playerId(Player player) {
        if (player == null) {
            return "";
        }
        try {
            UUID uniqueId = player.getUniqueId();
            return uniqueId == null ? "" : uniqueId.toString();
        } catch (RuntimeException exception) {
            return "";
        }
    }

    private String playerName(Player player) {
        if (player == null) {
            return "";
        }
        try {
            return player.getName();
        } catch (RuntimeException exception) {
            return "";
        }
    }
}
