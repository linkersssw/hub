package com.yourserver.hub.command;

import com.yourserver.hub.config.ConfigReloadResult;
import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.ConfigValidationError;
import com.yourserver.hub.config.model.RuntimeConfig;
import com.yourserver.hub.lobby.LobbyDistributionService;
import com.yourserver.hub.lobby.LobbyWorldCandidate;
import com.yourserver.hub.lobby.LobbyWorldOperationResult;
import com.yourserver.hub.lobby.LobbyWorldOperationStatus;
import com.yourserver.hub.lobby.LobbyWorldRegistry;
import com.yourserver.hub.lobby.LobbyWorldState;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.message.MessagePlaceholders;
import com.yourserver.hub.message.MessageService;
import com.yourserver.hub.protection.ProtectionService;
import com.yourserver.hub.proxy.ConfiguredProxyService;
import com.yourserver.hub.proxy.ProxyStatusSnapshot;
import com.yourserver.hub.proxy.ProxyTransportState;
import com.yourserver.hub.proxy.ServerStatusDiagnosticsEntry;
import com.yourserver.hub.proxy.ServerStatusDiagnosticsSnapshot;
import com.yourserver.hub.proxy.ServerStatusService;
import com.yourserver.hub.reload.ReloadReconciliationService;
import com.yourserver.hub.reload.ReloadReconciliationSummary;
import com.yourserver.hub.spawn.SpawnService;
import com.yourserver.network.shared.proxy.ProxyServerStatus;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

public final class HubCoreCommand implements CommandExecutor, TabCompleter {
    private static final List<String> LOBBYWORLD_ACTIONS = List.of("status", "load", "drain", "tp");

    private final JavaPlugin plugin;
    private final Supplier<RuntimeConfig> runtimeConfigSupplier;
    private final Supplier<ConfigReloadResult> configReloader;
    private final HubCoreMessenger messenger;
    private final ConfiguredProxyService configuredProxyService;
    private final ServerStatusService serverStatusService;
    private final ReloadReconciliationService reloadReconciliationService;
    private final LobbyDebugDiagnostics lobbyDebugDiagnostics;
    private final Supplier<List<LobbyWorldCandidate>> lobbyWorldCandidatesSupplier;
    private final Function<String, LobbyWorldOperationResult> lobbyWorldLoader;
    private final Function<String, LobbyWorldOperationResult> lobbyWorldDrainer;
    private final Runnable runtimeProtectionApplier;
    private final BiFunction<String, World, Location> lobbyTeleportTargetResolver;
    private final BiFunction<Player, Location, CompletableFuture<Boolean>> playerTeleporter;

    public HubCoreCommand(JavaPlugin plugin, ConfigService configService, MessageService messageService,
                          ConfiguredProxyService configuredProxyService,
                          ServerStatusService serverStatusService, ReloadReconciliationService reloadReconciliationService,
                          LobbyWorldRegistry lobbyWorldRegistry, SpawnService spawnService,
                          ProtectionService protectionService, LobbyDistributionService lobbyDistributionService) {
        this(
                plugin,
                Objects.requireNonNull(configService, "configService")::current,
                configService::reload,
                new MessageServiceHubCoreMessenger(messageService),
                configuredProxyService,
                serverStatusService,
                reloadReconciliationService,
                LobbyDebugDiagnostics.fromServices(configService, lobbyWorldRegistry, spawnService,
                        reloadReconciliationService,
                        Objects.requireNonNull(lobbyDistributionService, "lobbyDistributionService").telemetry()),
                Objects.requireNonNull(lobbyWorldRegistry, "lobbyWorldRegistry")::candidates,
                lobbyWorldRegistry::load,
                lobbyWorldRegistry::drain,
                Objects.requireNonNull(protectionService, "protectionService")::applyRuntimeWorldProtection,
                (spawnId, world) -> spawnService.getSpawn(spawnId)
                        .filter(spawn -> spawn.getWorld() != null
                                && spawn.getWorld().getName().equals(world.getName()))
                        .orElseGet(world::getSpawnLocation),
                Player::teleportAsync
        );
    }

    HubCoreCommand(JavaPlugin plugin, Supplier<RuntimeConfig> runtimeConfigSupplier,
                   Supplier<ConfigReloadResult> configReloader, HubCoreMessenger messenger,
                   ConfiguredProxyService configuredProxyService, ServerStatusService serverStatusService,
                   ReloadReconciliationService reloadReconciliationService,
                   LobbyDebugDiagnostics lobbyDebugDiagnostics) {
        this(plugin, runtimeConfigSupplier, configReloader, messenger, configuredProxyService, serverStatusService,
                reloadReconciliationService, lobbyDebugDiagnostics, List::of,
                worldName -> new LobbyWorldOperationResult(LobbyWorldOperationStatus.NOT_CONFIGURED, worldName, null,
                        "not configured"),
                worldName -> new LobbyWorldOperationResult(LobbyWorldOperationStatus.NOT_CONFIGURED, worldName, null,
                        "not configured"),
                () -> {
                },
                (spawnId, world) -> null,
                (player, location) -> CompletableFuture.completedFuture(false));
    }

    HubCoreCommand(JavaPlugin plugin, Supplier<RuntimeConfig> runtimeConfigSupplier,
                   Supplier<ConfigReloadResult> configReloader, HubCoreMessenger messenger,
                   ConfiguredProxyService configuredProxyService, ServerStatusService serverStatusService,
                   ReloadReconciliationService reloadReconciliationService,
                   LobbyDebugDiagnostics lobbyDebugDiagnostics,
                   Supplier<List<LobbyWorldCandidate>> lobbyWorldCandidatesSupplier,
                   Function<String, LobbyWorldOperationResult> lobbyWorldLoader,
                   Function<String, LobbyWorldOperationResult> lobbyWorldDrainer,
                   Runnable runtimeProtectionApplier,
                   BiFunction<String, World, Location> lobbyTeleportTargetResolver,
                   BiFunction<Player, Location, CompletableFuture<Boolean>> playerTeleporter) {
        this.plugin = plugin;
        this.runtimeConfigSupplier = Objects.requireNonNull(runtimeConfigSupplier, "runtimeConfigSupplier");
        this.configReloader = Objects.requireNonNull(configReloader, "configReloader");
        this.messenger = Objects.requireNonNull(messenger, "messenger");
        this.configuredProxyService = configuredProxyService;
        this.serverStatusService = serverStatusService;
        this.reloadReconciliationService = reloadReconciliationService;
        this.lobbyDebugDiagnostics = Objects.requireNonNull(lobbyDebugDiagnostics, "lobbyDebugDiagnostics");
        this.lobbyWorldCandidatesSupplier = Objects.requireNonNull(lobbyWorldCandidatesSupplier,
                "lobbyWorldCandidatesSupplier");
        this.lobbyWorldLoader = Objects.requireNonNull(lobbyWorldLoader, "lobbyWorldLoader");
        this.lobbyWorldDrainer = Objects.requireNonNull(lobbyWorldDrainer, "lobbyWorldDrainer");
        this.runtimeProtectionApplier = Objects.requireNonNull(runtimeProtectionApplier, "runtimeProtectionApplier");
        this.lobbyTeleportTargetResolver = Objects.requireNonNull(lobbyTeleportTargetResolver,
                "lobbyTeleportTargetResolver");
        this.playerTeleporter = Objects.requireNonNull(playerTeleporter, "playerTeleporter");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!hasAccess(sender)) {
            messenger.send(sender, MessageKey.GENERAL_NO_PERMISSION);
            return true;
        }

        HubCoreSubcommand subcommand = args.length == 0
                ? HubCoreSubcommand.INFO
                : HubCoreSubcommand.from(args[0]).orElse(HubCoreSubcommand.INFO);

        if (subcommand == HubCoreSubcommand.RELOAD) {
            reload(sender);
            return true;
        }

        if (subcommand == HubCoreSubcommand.DEBUG) {
            debug(sender, args);
            return true;
        }

        if (subcommand == HubCoreSubcommand.LOBBY_DEBUG) {
            lobbyDebug(sender);
            return true;
        }

        if (subcommand == HubCoreSubcommand.LOBBYWORLD) {
            lobbyWorld(sender, args);
            return true;
        }

        if (subcommand == HubCoreSubcommand.STATUS) {
            status(sender);
            return true;
        }

        info(sender);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!hasAccess(sender)) {
            return List.of();
        }
        if (args.length == 2 && "debug".equalsIgnoreCase(args[0])) {
            return startsWith(List.of("lobby"), args[1]);
        }
        if (args.length == 2 && "lobbyworld".equalsIgnoreCase(args[0])) {
            return startsWith(LOBBYWORLD_ACTIONS, args[1]);
        }
        if (args.length == 3 && "lobbyworld".equalsIgnoreCase(args[0])) {
            String action = args[1].toLowerCase();
            if ("load".equals(action)) {
                return startsWith(loadableLobbyWorldNames(), args[2]);
            }
            if ("drain".equals(action)) {
                return startsWith(drainableLobbyWorldNames(), args[2]);
            }
            if ("tp".equals(action)) {
                return startsWith(teleportableLobbyWorldNames(), args[2]);
            }
        }
        if (args.length != 1) {
            return List.of();
        }
        return startsWith(HubCoreSubcommand.literals(), args[0]);
    }

    private List<String> startsWith(List<String> values, String rawPrefix) {
        String prefix = rawPrefix.toLowerCase();
        List<String> matches = new ArrayList<>();
        for (String literal : values) {
            if (literal.toLowerCase().startsWith(prefix)) {
                matches.add(literal);
            }
        }
        return matches;
    }

    private List<String> loadableLobbyWorldNames() {
        List<LobbyWorldCandidate> candidates = lobbyWorldCandidatesSupplier.get();
        List<String> names = candidates.stream()
                .filter(this::loadableLobbyWorld)
                .map(LobbyWorldCandidate::name)
                .toList();
        if (!candidates.isEmpty()) {
            return names;
        }
        return runtimeConfigSupplier.get().lobbyDistribution().worlds().stream()
                .filter(com.yourserver.hub.config.model.LobbyWorldSettings::enabled)
                .map(com.yourserver.hub.config.model.LobbyWorldSettings::name)
                .toList();
    }

    private List<String> drainableLobbyWorldNames() {
        return lobbyWorldCandidatesSupplier.get().stream()
                .filter(this::drainableLobbyWorld)
                .map(LobbyWorldCandidate::name)
                .toList();
    }

    private List<String> teleportableLobbyWorldNames() {
        List<LobbyWorldCandidate> candidates = lobbyWorldCandidatesSupplier.get();
        List<String> preferred = candidates.stream()
                .filter(candidate -> candidate.world() != null && candidate.state() == LobbyWorldState.LOADED)
                .map(LobbyWorldCandidate::name)
                .toList();
        List<String> fallback = candidates.stream()
                .filter(candidate -> loadedLobbyWorld(candidate) && candidate.state() != LobbyWorldState.LOADED)
                .map(LobbyWorldCandidate::name)
                .toList();
        List<String> names = new ArrayList<>(preferred.size() + fallback.size());
        names.addAll(preferred);
        names.addAll(fallback);
        return names;
    }

    private void reload(CommandSender sender) {
        ConfigReloadResult result = configReloader.get();
        if (result.success()) {
            reloadReconciliationService.handleSuccessfulReload(result.durationMs());
            messenger.send(sender, MessageKey.GENERAL_RELOAD_SUCCESS,
                    Map.of(MessagePlaceholders.TIME, Long.toString(result.durationMs())));
            return;
        }

        reloadReconciliationService.handleFailedReload(result.durationMs(), result.errors().size());
        messenger.send(sender, MessageKey.GENERAL_RELOAD_FAILED);
        for (ConfigValidationError error : result.errors()) {
            messenger.send(sender, MessageKey.GENERAL_VALIDATION_ERROR, Map.of(
                    MessagePlaceholders.FILE, error.file(),
                    MessagePlaceholders.PATH, error.path(),
                    MessagePlaceholders.MESSAGE, error.message()
            ));
        }
    }

    private void info(CommandSender sender) {
        RuntimeConfig runtimeConfig = runtimeConfigSupplier.get();
        ReloadReconciliationSummary summary = reloadReconciliationService.lastSummary();
        ProxyStatusSnapshot proxyStatus = configuredProxyService.statusSnapshot();
        messenger.send(sender, MessageKey.HUBCORE_INFO_HEADER);
        messenger.send(sender, MessageKey.HUBCORE_INFO_VERSION,
                Map.of(MessagePlaceholders.VERSION, plugin.getPluginMeta().getVersion()));
        messenger.send(sender, MessageKey.HUBCORE_INFO_CONFIG,
                Map.of(MessagePlaceholders.STATUS, messenger.raw(MessageKey.STATUS_LOADED)));
        messenger.send(sender, MessageKey.HUBCORE_INFO_RELOAD, Map.of(
                MessagePlaceholders.SUCCESSES,
                Long.toString(reloadReconciliationService.successfulReloadCount()),
                MessagePlaceholders.FAILURES,
                Long.toString(reloadReconciliationService.failedReloadCount())
        ));
        messenger.send(sender, MessageKey.HUBCORE_INFO_SPAWN,
                Map.of(MessagePlaceholders.STATUS, runtimeConfig.spawnData().isSet()
                        ? messenger.raw(MessageKey.STATUS_SET)
                        : messenger.raw(MessageKey.STATUS_NOT_SET)));
        messenger.send(sender, MessageKey.HUBCORE_INFO_PROXY, Map.of(
                MessagePlaceholders.MODE, proxyStatus.configuredMode(),
                MessagePlaceholders.CHANNEL, proxyStatus.channel()
        ));
        messenger.send(sender, MessageKey.HUBCORE_INFO_PROXY_STATUS, Map.of(
                MessagePlaceholders.ADAPTER, proxyStatus.activeAdapter(),
                MessagePlaceholders.FALLBACK, messenger.raw(proxyStatus.fallbackEnabled()
                        ? MessageKey.STATUS_ENABLED
                        : MessageKey.STATUS_DISABLED),
                MessagePlaceholders.TRANSPORT, messenger.raw(transportStatusKey(proxyStatus.transportState())),
                MessagePlaceholders.PENDING, Integer.toString(proxyStatus.pendingRequests())
        ));
        messenger.send(sender, MessageKey.HUBCORE_INFO_HOTBAR, Map.of(
                MessagePlaceholders.COUNT, Integer.toString(runtimeConfig.hotbar().items().size())
        ));
        messenger.send(sender, MessageKey.HUBCORE_INFO_HOTBAR_STATUS, Map.of(
                MessagePlaceholders.RECONCILED, Integer.toString(summary.lobbyPlayersReconciled())
        ));
        messenger.send(sender, MessageKey.HUBCORE_INFO_MENUS,
                Map.of(
                        MessagePlaceholders.COUNT, Integer.toString(runtimeConfig.menus().count())
                ));
        messenger.send(sender, MessageKey.HUBCORE_INFO_MENUS_STATUS, Map.of(
                MessagePlaceholders.CLOSED, Integer.toString(summary.closedMenus())
        ));
    }

    private void debug(CommandSender sender, String[] args) {
        if (args.length >= 2 && "lobby".equalsIgnoreCase(args[1])) {
            lobbyDebug(sender);
            return;
        }
        messenger.send(sender, MessageKey.HUBCORE_USAGE_DEBUG_LOBBY);
    }

    private void lobbyDebug(CommandSender sender) {
        lobbyDebugDiagnostics.send(sender, messenger);
    }

    private void lobbyWorld(CommandSender sender, String[] args) {
        if (args.length < 2 || "status".equalsIgnoreCase(args[1])) {
            lobbyDebug(sender);
            return;
        }

        String action = args[1].toLowerCase();
        if ("create".equals(action)) {
            messenger.send(sender, MessageKey.HUBCORE_LOBBYWORLD_CREATE_REMOVED);
            return;
        }
        if ("load".equals(action)) {
            if (args.length < 3) {
                messenger.send(sender, MessageKey.HUBCORE_USAGE_LOBBYWORLD_LOAD);
                return;
            }
            handleLobbyWorldOperation(sender, "load", lobbyWorldLoader.apply(args[2]), true);
            return;
        }
        if ("drain".equals(action)) {
            if (args.length < 3) {
                messenger.send(sender, MessageKey.HUBCORE_USAGE_LOBBYWORLD_DRAIN);
                return;
            }
            handleLobbyWorldOperation(sender, "drain", lobbyWorldDrainer.apply(args[2]), false);
            return;
        }
        if ("tp".equals(action)) {
            if (args.length < 3) {
                messenger.send(sender, MessageKey.HUBCORE_USAGE_LOBBYWORLD_TP);
                return;
            }
            teleportToLobbyWorld(sender, args[2]);
            return;
        }

        messenger.send(sender, MessageKey.HUBCORE_USAGE_LOBBYWORLD_ROOT);
    }

    private void teleportToLobbyWorld(CommandSender sender, String worldName) {
        if (!(sender instanceof Player player)) {
            messenger.send(sender, MessageKey.GENERAL_PLAYER_ONLY);
            return;
        }

        Optional<LobbyWorldCandidate> candidate = lobbyWorldCandidatesSupplier.get().stream()
                .filter(lobbyWorld -> lobbyWorld.name().equalsIgnoreCase(worldName))
                .findFirst();
        if (candidate.isEmpty()) {
            messenger.send(sender, MessageKey.HUBCORE_LOBBYWORLD_NOT_REGISTERED,
                    Map.of(MessagePlaceholders.WORLD_NAME, worldName));
            return;
        }

        LobbyWorldCandidate lobbyWorld = candidate.get();
        if (!loadedLobbyWorld(lobbyWorld)) {
            messenger.send(sender, MessageKey.HUBCORE_LOBBYWORLD_NOT_LOADED, Map.of(
                    MessagePlaceholders.WORLD_NAME, lobbyWorld.name(),
                    MessagePlaceholders.STATE, lobbyWorld.state().name()
            ));
            return;
        }

        Location target;
        try {
            target = lobbyTeleportTargetResolver.apply(lobbyWorld.spawnId(), lobbyWorld.world());
        } catch (RuntimeException exception) {
            messenger.send(sender, MessageKey.HUBCORE_LOBBYWORLD_TELEPORT_TARGET_ERROR,
                    Map.of(MessagePlaceholders.WORLD_NAME, lobbyWorld.name()));
            return;
        }
        if (target == null || target.getWorld() == null) {
            messenger.send(sender, MessageKey.HUBCORE_LOBBYWORLD_NO_TELEPORT_TARGET,
                    Map.of(MessagePlaceholders.WORLD_NAME, lobbyWorld.name()));
            return;
        }

        messenger.send(sender, MessageKey.HUBCORE_LOBBYWORLD_TELEPORT_START,
                Map.of(MessagePlaceholders.WORLD_NAME, lobbyWorld.name()));
        CompletableFuture<Boolean> teleportFuture;
        try {
            teleportFuture = playerTeleporter.apply(player, target);
        } catch (RuntimeException exception) {
            messenger.send(sender, MessageKey.HUBCORE_LOBBYWORLD_TELEPORT_START_FAILED,
                    Map.of(MessagePlaceholders.WORLD_NAME, lobbyWorld.name()));
            return;
        }
        if (teleportFuture == null) {
            messenger.send(sender, MessageKey.HUBCORE_LOBBYWORLD_TELEPORT_START_FAILED,
                    Map.of(MessagePlaceholders.WORLD_NAME, lobbyWorld.name()));
            return;
        }
        teleportFuture.whenComplete((success, error) -> runCommandFeedback(() -> {
            if (!player.isOnline()) {
                return;
            }
            if (error != null) {
                messenger.send(player, MessageKey.HUBCORE_LOBBYWORLD_TELEPORT_FAILED,
                        Map.of(MessagePlaceholders.WORLD_NAME, lobbyWorld.name()));
                return;
            }
            if (Boolean.TRUE.equals(success)) {
                messenger.send(player, MessageKey.HUBCORE_LOBBYWORLD_TELEPORT_SUCCESS,
                        Map.of(MessagePlaceholders.WORLD_NAME, lobbyWorld.name()));
                return;
            }
            messenger.send(player, MessageKey.HUBCORE_LOBBYWORLD_TELEPORT_NOT_COMPLETED,
                    Map.of(MessagePlaceholders.WORLD_NAME, lobbyWorld.name()));
        }));
    }

    private boolean loadedLobbyWorld(LobbyWorldCandidate candidate) {
        return candidate.world() != null
                && (candidate.state() == LobbyWorldState.LOADED
                || candidate.state() == LobbyWorldState.DRAINING
                || candidate.state() == LobbyWorldState.SPAWN_INVALID);
    }

    private boolean loadableLobbyWorld(LobbyWorldCandidate candidate) {
        return candidate.state() == LobbyWorldState.UNLOADED
                || candidate.state() == LobbyWorldState.LOAD_FAILED;
    }

    private boolean drainableLobbyWorld(LobbyWorldCandidate candidate) {
        return candidate.world() != null
                && candidate.state() == LobbyWorldState.LOADED
                && candidate.acceptingNewPlayers();
    }

    private void handleLobbyWorldOperation(CommandSender sender, String action, LobbyWorldOperationResult result,
                                           boolean applyProtectionsOnSuccess) {
        if (applyProtectionsOnSuccess && result.success()) {
            runtimeProtectionApplier.run();
        }

        String color = result.success() ? "<green>" : "<red>";
        String state = result.state() == null ? messenger.raw(MessageKey.VALUE_UNKNOWN) : result.state().name();
        messenger.send(sender, MessageKey.HUBCORE_LOBBYWORLD_OPERATION_RESULT, Map.of(
                MessagePlaceholders.STATUS_COLOR, color,
                MessagePlaceholders.ACTION, action,
                MessagePlaceholders.STATUS, result.status().name(),
                MessagePlaceholders.WORLD_NAME, result.worldName(),
                MessagePlaceholders.STATE, state,
                MessagePlaceholders.REASON, blank(result.reason())
        ));
    }

    private void runCommandFeedback(Runnable task) {
        if (plugin == null) {
            task.run();
            return;
        }
        plugin.getServer().getScheduler().runTask(plugin, task);
    }

    private void status(CommandSender sender) {
        ProxyStatusSnapshot proxyStatus = configuredProxyService.statusSnapshot();
        ServerStatusDiagnosticsSnapshot status = serverStatusService.diagnosticsSnapshot();

        messenger.send(sender, MessageKey.HUBCORE_STATUS_DEBUG_HEADER);
        messenger.send(sender, MessageKey.HUBCORE_STATUS_DEBUG_PROXY_MODE, Map.of(
                MessagePlaceholders.MODE, proxyStatus.configuredMode(),
                MessagePlaceholders.ADAPTER, proxyStatus.activeAdapter()
        ));
        messenger.send(sender, MessageKey.HUBCORE_STATUS_DEBUG_CHANNELS, Map.of(
                MessagePlaceholders.CONNECT_CHANNEL, proxyStatus.channel(),
                MessagePlaceholders.STATUS_CHANNEL, status.channel()
        ));
        messenger.send(sender, MessageKey.HUBCORE_STATUS_DEBUG_POLLING, Map.of(
                MessagePlaceholders.STATUS, enabledLabel(status.enabled()),
                MessagePlaceholders.INTERVAL, Integer.toString(status.updateIntervalSeconds()),
                MessagePlaceholders.TIMEOUT, Integer.toString(status.requestTimeoutMs()),
                MessagePlaceholders.STALE_SECONDS, Integer.toString(status.staleAfterSeconds())
        ));
        messenger.send(sender, MessageKey.HUBCORE_STATUS_DEBUG_LAST_UPDATE,
                Map.of(MessagePlaceholders.UPDATED_AT, formatMillis(status.lastSuccessfulUpdateAtMillis())));
        messenger.send(sender, MessageKey.HUBCORE_STATUS_DEBUG_PENDING, Map.of(
                MessagePlaceholders.STATUS_PENDING, Integer.toString(status.pendingRequests()),
                MessagePlaceholders.CONNECT_PENDING, Integer.toString(proxyStatus.pendingRequests())
        ));
        messenger.send(sender, MessageKey.HUBCORE_STATUS_DEBUG_SERVER_IDS,
                Map.of(MessagePlaceholders.SERVER_IDS, formatServerIds(status.configuredServerIds())));

        for (ServerStatusDiagnosticsEntry entry : status.serverStatuses()) {
            messenger.send(sender, MessageKey.HUBCORE_STATUS_DEBUG_SERVER_LINE, serverStatusPlaceholders(entry));
        }

        messenger.send(sender, MessageKey.HUBCORE_STATUS_DEBUG_LAST_DECODE_ERROR,
                Map.of(MessagePlaceholders.MESSAGE,
                        formatDiagnosticMessage(status.lastDecodeErrorAtMillis(), status.lastDecodeError())));
        messenger.send(sender, MessageKey.HUBCORE_STATUS_DEBUG_LAST_TIMEOUT,
                Map.of(MessagePlaceholders.MESSAGE,
                        formatDiagnosticMessage(status.lastTimeoutAtMillis(), status.lastTimeout())));
    }

    private MessageKey transportStatusKey(ProxyTransportState transportState) {
        return switch (transportState) {
            case READY -> MessageKey.STATUS_READY;
            case ACTIVE -> MessageKey.STATUS_ACTIVE;
            case STATELESS -> MessageKey.STATUS_STATELESS;
        };
    }

    private String enabledLabel(boolean enabled) {
        return messenger.raw(enabled ? MessageKey.STATUS_ENABLED : MessageKey.STATUS_DISABLED);
    }

    private String formatServerIds(List<String> serverIds) {
        if (serverIds.isEmpty()) {
            return messenger.raw(MessageKey.VALUE_NONE);
        }
        return String.join(", ", serverIds);
    }

    private Map<String, String> serverStatusPlaceholders(ServerStatusDiagnosticsEntry entry) {
        return Map.of(
                MessagePlaceholders.SERVER, entry.serverId(),
                MessagePlaceholders.STATUS_COLORED, statusColor(entry.status()) + serverStatusLabel(entry.status()),
                MessagePlaceholders.PLAYERS, Integer.toString(entry.players()),
                MessagePlaceholders.MAX_PLAYERS, Integer.toString(entry.maxPlayers()),
                MessagePlaceholders.UPDATED_AT, formatMillis(entry.updatedAtMillis()),
                MessagePlaceholders.EXTRA, serverStatusExtra(entry)
        );
    }

    private String serverStatusExtra(ServerStatusDiagnosticsEntry entry) {
        StringBuilder extra = new StringBuilder();
        if (entry.stale()) {
            extra.append(messenger.raw(MessageKey.HUBCORE_STATUS_DEBUG_EXTRA_STALE));
        }
        if (!entry.message().isBlank()) {
            extra.append(messenger.raw(MessageKey.HUBCORE_STATUS_DEBUG_EXTRA_MESSAGE)
                    .replace("<" + MessagePlaceholders.MESSAGE + ">", stripMiniMessageTokens(entry.message())));
        }
        return extra.toString();
    }

    private String statusColor(ProxyServerStatus status) {
        return switch (status) {
            case ONLINE -> "<green>";
            case OFFLINE, NOT_REGISTERED -> "<red>";
            case UNKNOWN -> "<yellow>";
        };
    }

    private String serverStatusLabel(ProxyServerStatus status) {
        return switch (status) {
            case ONLINE -> messenger.raw(MessageKey.SERVER_STATUS_ONLINE);
            case OFFLINE -> messenger.raw(MessageKey.SERVER_STATUS_OFFLINE);
            case NOT_REGISTERED -> messenger.raw(MessageKey.SERVER_STATUS_UNAVAILABLE);
            case UNKNOWN -> messenger.raw(MessageKey.SERVER_STATUS_CHECKING);
        };
    }

    private String formatDiagnosticMessage(long atMillis, String message) {
        if (atMillis <= 0L || message == null || message.isBlank()) {
            return messenger.raw(MessageKey.VALUE_NONE);
        }
        return formatMillis(atMillis) + " - " + stripMiniMessageTokens(message);
    }

    private String formatMillis(long millis) {
        if (millis <= 0L) {
            return messenger.raw(MessageKey.VALUE_NEVER);
        }
        return DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(millis));
    }

    private String blank(String value) {
        return value == null || value.isBlank() ? messenger.raw(MessageKey.VALUE_EMPTY) : value;
    }

    private String stripMiniMessageTokens(String value) {
        return value.replace("<", "").replace(">", "");
    }

    private boolean hasAccess(CommandSender sender) {
        String permission = runtimeConfigSupplier.get().commands().hubcorePermission();
        return permission.isBlank() || sender.hasPermission(permission);
    }
}
