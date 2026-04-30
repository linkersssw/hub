package com.yourserver.hub.lobby;

import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.LobbyDistributionSettings;
import com.yourserver.hub.config.model.LobbyWorldSettings;
import com.yourserver.hub.config.model.RuntimeConfig;
import com.yourserver.hub.config.model.ServerRole;
import com.yourserver.hub.spawn.SpawnService;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LobbyWorldRegistry {
    private final Supplier<RuntimeConfig> runtimeConfigSupplier;
    private final LobbyWorldResolver worldResolver;
    private final BiPredicate<String, World> spawnValidator;
    private final BooleanSupplier mainThread;
    private final Logger logger;
    private final Set<String> runtimeDrainedWorlds = ConcurrentHashMap.newKeySet();
    private volatile List<LobbyWorldCandidate> candidates = List.of();

    public LobbyWorldRegistry(JavaPlugin plugin, ConfigService configService, SpawnService spawnService) {
        this(
                Objects.requireNonNull(configService, "configService")::current,
                new BukkitLobbyWorldResolver(plugin),
                Objects.requireNonNull(spawnService, "spawnService")::hasValidPerWorldSpawn,
                Bukkit::isPrimaryThread,
                Objects.requireNonNull(plugin, "plugin").getLogger()
        );
    }

    LobbyWorldRegistry(Supplier<RuntimeConfig> runtimeConfigSupplier, LobbyWorldResolver worldResolver,
                       BiPredicate<String, World> spawnValidator, BooleanSupplier mainThread, Logger logger) {
        this.runtimeConfigSupplier = Objects.requireNonNull(runtimeConfigSupplier, "runtimeConfigSupplier");
        this.worldResolver = Objects.requireNonNull(worldResolver, "worldResolver");
        this.spawnValidator = Objects.requireNonNull(spawnValidator, "spawnValidator");
        this.mainThread = Objects.requireNonNull(mainThread, "mainThread");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    // Main-thread only: uses Bukkit world API through LobbyWorldResolver.
    public void refresh() {
        if (!mainThread.getAsBoolean()) {
            logger.warning("LobbyWorldRegistry.refresh() was called off the main thread; lobby snapshot unchanged.");
            return;
        }

        RuntimeConfig runtimeConfig = runtimeConfigSupplier.get();
        if (runtimeConfig.server().role() != ServerRole.MODE_LOBBY) {
            candidates = List.of();
            logger.fine("Lobby world registry inactive for server role " + runtimeConfig.server().role() + ".");
            return;
        }

        LobbyDistributionSettings distribution = runtimeConfig.lobbyDistribution();
        if (!distribution.enabled()) {
            candidates = List.of();
            logger.info("Lobby distribution disabled for this server.");
            return;
        }

        List<LobbyWorldCandidate> refreshed = new ArrayList<>();
        for (LobbyWorldSettings settings : distribution.worlds()) {
            refreshed.add(refreshWorld(settings, distribution));
        }

        candidates = List.copyOf(refreshed);
        logSummary(candidates);
    }

    public List<LobbyWorldCandidate> candidates() {
        return candidates;
    }

    public LobbyWorldOperationResult load(String worldName) {
        RuntimeValidation validation = validateOperation(worldName);
        if (validation.result() != null) {
            return validation.result();
        }

        LobbyWorldSettings settings = validation.settings();
        String normalized = normalize(settings.name());
        try {
            if (!worldResolver.worldFolderExists(settings.name())) {
                refresh();
                return result(settings.name(), LobbyWorldOperationStatus.FOLDER_MISSING,
                        LobbyWorldState.FOLDER_MISSING, "folder missing");
            }

            World alreadyLoaded = worldResolver.world(settings.name());
            if (alreadyLoaded != null) {
                refresh();
                return result(settings.name(), LobbyWorldOperationStatus.ALREADY_LOADED,
                        stateOf(settings.name()), "already loaded");
            }

            World loaded = loadWorld(settings.name());
            refresh();
            if (loaded == null) {
                return result(settings.name(), LobbyWorldOperationStatus.LOAD_FAILED,
                        stateOf(settings.name()), "load failed");
            }

            return result(settings.name(), LobbyWorldOperationStatus.SUCCESS,
                    stateOf(settings.name()), "loaded");
        } catch (RuntimeException exception) {
            logger.log(Level.SEVERE, "Could not load lobby world '" + settings.name() + "'.", exception);
            refresh();
            return result(normalized, LobbyWorldOperationStatus.LOAD_FAILED, stateOf(settings.name()),
                    "load failed: " + exception.getMessage());
        }
    }

    public LobbyWorldOperationResult drain(String worldName) {
        RuntimeValidation validation = validateOperation(worldName);
        if (validation.result() != null) {
            return validation.result();
        }

        LobbyWorldSettings settings = validation.settings();
        LobbyWorldCandidate candidate = candidateByName(settings.name());
        if (candidate == null) {
            refresh();
            candidate = candidateByName(settings.name());
        }

        if (candidate == null || candidate.world() == null || !loadedForDrain(candidate.state())) {
            return result(settings.name(), LobbyWorldOperationStatus.NOT_LOADED,
                    candidate == null ? null : candidate.state(), "world is not loaded");
        }

        String normalized = normalize(settings.name());
        boolean changed = runtimeDrainedWorlds.add(normalized);
        refresh();
        return result(settings.name(),
                changed ? LobbyWorldOperationStatus.SUCCESS : LobbyWorldOperationStatus.ALREADY_DRAINING,
                stateOf(settings.name()),
                changed ? "drained" : "already draining");
    }

    private LobbyWorldCandidate refreshWorld(LobbyWorldSettings settings, LobbyDistributionSettings distribution) {
        if (!settings.enabled()) {
            return candidate(settings, null, LobbyWorldState.DISABLED, 0);
        }

        try {
            if (!worldResolver.worldFolderExists(settings.name())) {
                logger.warning("Configured lobby world folder is missing or invalid: " + settings.name());
                return candidate(settings, null, LobbyWorldState.FOLDER_MISSING, 0);
            }

            World world = worldResolver.world(settings.name());
            if (world == null) {
                if (!distribution.autoLoadWorldsOnStart()) {
                    logger.warning("Configured lobby world folder exists but world is not loaded: " + settings.name());
                    return candidate(settings, null, LobbyWorldState.UNLOADED, 0);
                }
                world = loadWorld(settings.name());
                if (world == null) {
                    return candidate(settings, null, LobbyWorldState.LOAD_FAILED, 0);
                }
            }

            int currentPlayers = worldResolver.playerCount(world);
            if (!spawnValidator.test(settings.spawnId(), world)) {
                logger.warning("Configured lobby world has no valid per-world spawn for spawn-id '"
                        + settings.spawnId() + "': " + settings.name());
                return candidate(settings, world, LobbyWorldState.SPAWN_INVALID, currentPlayers);
            }
            boolean acceptingNewPlayers = settings.acceptingNewPlayers()
                    && !runtimeDrainedWorlds.contains(normalize(settings.name()));
            LobbyWorldState state = acceptingNewPlayers
                    ? LobbyWorldState.LOADED
                    : LobbyWorldState.DRAINING;
            return candidate(settings, world, state, currentPlayers, acceptingNewPlayers);
        } catch (RuntimeException exception) {
            logger.log(Level.SEVERE, "Could not refresh lobby world '" + settings.name() + "'.", exception);
            return candidate(settings, null, LobbyWorldState.FAILED, 0);
        }
    }

    private World loadWorld(String name) {
        try {
            World world = worldResolver.loadWorld(name);
            if (world == null) {
                logger.warning("Configured lobby world folder exists but Bukkit did not load world: " + name);
            }
            return world;
        } catch (RuntimeException exception) {
            logger.log(Level.SEVERE, "Could not load configured lobby world '" + name + "'.", exception);
            return null;
        }
    }

    private LobbyWorldCandidate candidate(LobbyWorldSettings settings, World world, LobbyWorldState state,
                                          int currentPlayers) {
        return candidate(settings, world, state, currentPlayers, settings.acceptingNewPlayers());
    }

    private LobbyWorldCandidate candidate(LobbyWorldSettings settings, World world, LobbyWorldState state,
                                          int currentPlayers, boolean acceptingNewPlayers) {
        return new LobbyWorldCandidate(
                settings.name(),
                world,
                state,
                acceptingNewPlayers,
                settings.capacity(),
                settings.softCapacity(),
                settings.spawnId(),
                currentPlayers
        );
    }

    private void logSummary(List<LobbyWorldCandidate> snapshot) {
        if (snapshot.isEmpty()) {
            logger.info("Lobby worlds: none configured.");
            return;
        }

        StringBuilder message = new StringBuilder("Lobby worlds:");
        for (LobbyWorldCandidate candidate : snapshot) {
            message.append(System.lineSeparator())
                    .append("- ")
                    .append(candidate.name())
                    .append(": ")
                    .append(candidate.state());
            if (candidate.state() == LobbyWorldState.LOADED || candidate.state() == LobbyWorldState.DRAINING) {
                message.append(", accepting=")
                        .append(candidate.acceptingNewPlayers())
                        .append(", players=")
                        .append(candidate.currentPlayers())
                        .append("/")
                        .append(candidate.capacity());
            }
        }
        logger.info(message.toString());
    }

    private RuntimeValidation validateOperation(String rawWorldName) {
        if (!mainThread.getAsBoolean()) {
            return new RuntimeValidation(null, result(rawWorldName, LobbyWorldOperationStatus.OFF_MAIN_THREAD,
                    null, "operation must run on main thread"));
        }

        RuntimeConfig runtimeConfig = runtimeConfigSupplier.get();
        if (runtimeConfig.server().role() != ServerRole.MODE_LOBBY) {
            return new RuntimeValidation(null, result(rawWorldName, LobbyWorldOperationStatus.NOT_MODE_LOBBY,
                    null, "server role is not MODE_LOBBY"));
        }

        LobbyDistributionSettings distribution = runtimeConfig.lobbyDistribution();
        if (!distribution.enabled()) {
            return new RuntimeValidation(null, result(rawWorldName, LobbyWorldOperationStatus.DISTRIBUTION_DISABLED,
                    null, "lobby distribution is disabled"));
        }

        LobbyWorldSettings settings = settingsByName(distribution, rawWorldName);
        if (settings == null) {
            return new RuntimeValidation(null, result(rawWorldName, LobbyWorldOperationStatus.NOT_CONFIGURED,
                    null, "world is not configured"));
        }
        if (!settings.enabled()) {
            return new RuntimeValidation(settings, result(settings.name(), LobbyWorldOperationStatus.WORLD_DISABLED,
                    LobbyWorldState.DISABLED, "world is disabled in config"));
        }
        return new RuntimeValidation(settings, null);
    }

    private LobbyWorldSettings settingsByName(LobbyDistributionSettings distribution, String rawWorldName) {
        String normalized = normalize(rawWorldName);
        return distribution.worlds().stream()
                .filter(settings -> normalize(settings.name()).equals(normalized))
                .findFirst()
                .orElse(null);
    }

    private LobbyWorldCandidate candidateByName(String rawWorldName) {
        String normalized = normalize(rawWorldName);
        return candidates.stream()
                .filter(candidate -> normalize(candidate.name()).equals(normalized))
                .findFirst()
                .orElse(null);
    }

    private LobbyWorldState stateOf(String rawWorldName) {
        LobbyWorldCandidate candidate = candidateByName(rawWorldName);
        return candidate == null ? null : candidate.state();
    }

    private boolean loadedForDrain(LobbyWorldState state) {
        return state == LobbyWorldState.LOADED
                || state == LobbyWorldState.DRAINING
                || state == LobbyWorldState.SPAWN_INVALID;
    }

    private LobbyWorldOperationResult result(String worldName, LobbyWorldOperationStatus status,
                                             LobbyWorldState state, String reason) {
        return new LobbyWorldOperationResult(status, worldName == null ? "" : worldName, state,
                reason == null ? "" : reason);
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private record RuntimeValidation(
            LobbyWorldSettings settings,
            LobbyWorldOperationResult result
    ) {
    }
}
