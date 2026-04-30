package com.yourserver.hub.join;

import com.yourserver.hub.action.ActionContext;
import com.yourserver.hub.action.ActionService;
import com.yourserver.hub.action.ConsoleCommandHandler;
import com.yourserver.hub.action.MenuActionHandler;
import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.JoinCleanupSettings;
import com.yourserver.hub.config.model.JoinSettings;
import com.yourserver.hub.config.model.RuntimeConfig;
import com.yourserver.hub.config.model.ServerRole;
import com.yourserver.hub.lobby.LobbyAssignmentResult;
import com.yourserver.hub.lobby.LobbyAssignmentStatus;
import com.yourserver.hub.lobby.LobbyDistributionService;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.message.MessagePlaceholders;
import com.yourserver.hub.message.MessageService;
import com.yourserver.hub.proxy.ProxyService;
import com.yourserver.hub.scope.WorldScopeService;
import com.yourserver.hub.spawn.SpawnService;
import com.yourserver.hub.spawn.SpawnTeleportReason;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class JoinService {
    private static final String MAIN_HUB_SERVER_ID = "hub";
    private static final String DEBUG_PERMISSION = "hub.debug";
    private static final int MAX_FOOD_LEVEL = 20;
    private static final float FULL_SATURATION = 20.0F;
    private static final float EMPTY_EXP_PROGRESS = 0.0F;
    private static final int EMPTY_EXP_LEVEL = 0;
    private static final int EMPTY_TOTAL_EXP = 0;
    private static final int CLEAR_FIRE_TICKS = 0;
    private static final float RESET_FALL_DISTANCE = 0.0F;
    private static final long JOIN_ACTION_DELAY_TICKS = 1L;
    private static final long RESPAWN_TASK_DELAY_TICKS = 1L;
    private static final double DEFAULT_MAX_HEALTH = 20.0D;

    private final Supplier<RuntimeConfig> runtimeConfigSupplier;
    private final MessageService messageService;
    private final ActionService actionService;
    private final Predicate<Player> lobbyPlayer;
    private final Predicate<Location> lobbyLocation;
    private final JoinHotbarHook hotbarHook;
    private final ProxyService proxyService;
    private final JoinTaskScheduler scheduler;
    private final LobbyJoinAssigner lobbyJoinAssigner;
    private final SpawnJoinTeleporter spawnJoinTeleporter;
    private final BooleanSupplier spawnAvailable;
    private final Logger logger;
    private final AssignmentFeedbackSender assignmentFeedbackSender;
    private final MenuActionHandler unsupportedMenuActionHandler;
    private final ConsoleCommandHandler unsupportedConsoleCommandHandler;

    public JoinService(JavaPlugin plugin, ConfigService configService, MessageService messageService,
                       ActionService actionService, WorldScopeService worldScopeService, SpawnService spawnService,
                       ProxyService proxyService, JoinHotbarHook hotbarHook,
                       LobbyDistributionService lobbyDistributionService) {
        this(
                Objects.requireNonNull(configService, "configService")::current,
                messageService,
                actionService,
                Objects.requireNonNull(worldScopeService, "worldScopeService")::isLobbyPlayer,
                worldScopeService::isLobbyLocation,
                proxyService,
                hotbarHook,
                new BukkitJoinTaskScheduler(plugin),
                Objects.requireNonNull(lobbyDistributionService, "lobbyDistributionService")::assignOnJoin,
                Objects.requireNonNull(spawnService, "spawnService")::teleportToSpawn,
                spawnService::hasSpawn,
                Objects.requireNonNull(plugin, "plugin").getLogger(),
                messageService::send
        );
    }

    JoinService(Supplier<RuntimeConfig> runtimeConfigSupplier, MessageService messageService,
                ActionService actionService, Predicate<Player> lobbyPlayer, Predicate<Location> lobbyLocation,
                ProxyService proxyService, JoinHotbarHook hotbarHook,
                JoinTaskScheduler scheduler, LobbyJoinAssigner lobbyJoinAssigner,
                SpawnJoinTeleporter spawnJoinTeleporter, BooleanSupplier spawnAvailable, Logger logger) {
        this(runtimeConfigSupplier, messageService, actionService, lobbyPlayer, lobbyLocation, proxyService,
                hotbarHook, scheduler, lobbyJoinAssigner, spawnJoinTeleporter, spawnAvailable, logger,
                (player, key, placeholders) -> {
                    if (messageService != null) {
                        messageService.send(player, key, placeholders);
                    }
                });
    }

    JoinService(Supplier<RuntimeConfig> runtimeConfigSupplier, MessageService messageService,
                ActionService actionService, Predicate<Player> lobbyPlayer, Predicate<Location> lobbyLocation,
                ProxyService proxyService, JoinHotbarHook hotbarHook,
                JoinTaskScheduler scheduler, LobbyJoinAssigner lobbyJoinAssigner,
                SpawnJoinTeleporter spawnJoinTeleporter, BooleanSupplier spawnAvailable, Logger logger,
                AssignmentFeedbackSender assignmentFeedbackSender) {
        this.runtimeConfigSupplier = Objects.requireNonNull(runtimeConfigSupplier, "runtimeConfigSupplier");
        this.messageService = messageService;
        this.actionService = Objects.requireNonNull(actionService, "actionService");
        this.lobbyPlayer = Objects.requireNonNull(lobbyPlayer, "lobbyPlayer");
        this.lobbyLocation = Objects.requireNonNull(lobbyLocation, "lobbyLocation");
        this.proxyService = Objects.requireNonNull(proxyService, "proxyService");
        this.hotbarHook = Objects.requireNonNull(hotbarHook, "hotbarHook");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.lobbyJoinAssigner = Objects.requireNonNull(lobbyJoinAssigner, "lobbyJoinAssigner");
        this.spawnJoinTeleporter = Objects.requireNonNull(spawnJoinTeleporter, "spawnJoinTeleporter");
        this.spawnAvailable = Objects.requireNonNull(spawnAvailable, "spawnAvailable");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.assignmentFeedbackSender = Objects.requireNonNull(assignmentFeedbackSender,
                "assignmentFeedbackSender");
        this.unsupportedMenuActionHandler = (player, menuId) ->
                logger.warning("Unsupported join action attempted: OPEN_MENU");
        this.unsupportedConsoleCommandHandler = command ->
                logger.warning("Unsupported join action attempted: CONSOLE_COMMAND");
    }

    public void handleJoin(Player player) {
        Objects.requireNonNull(player, "player");
        if (!lobbyPlayer.test(player)) {
            return;
        }

        RuntimeConfig runtimeConfig = runtimeConfigSupplier.get();
        JoinSettings join = runtimeConfig.join();

        applyBaseState(player, join);
        applyOptionalCleanup(player, join.cleanup());
        clearInventoryIfEnabled(player, join);
        player.setGameMode(join.gameMode());

        if (shouldUseLobbyDistribution(runtimeConfig)) {
            runDistributionJoin(player, join);
            return;
        }

        runLegacyJoinTeleport(player, join);
    }

    private boolean shouldUseLobbyDistribution(RuntimeConfig runtimeConfig) {
        return runtimeConfig.server().role() == ServerRole.MODE_LOBBY
                && runtimeConfig.lobbyDistribution().enabled();
    }

    private void runDistributionJoin(Player player, JoinSettings join) {
        lobbyJoinAssigner.assignOnJoin(player).whenComplete((result, error) ->
                runSync(() -> handleDistributionResult(player, join, result, error)));
    }

    private void handleDistributionResult(Player player, JoinSettings join, LobbyAssignmentResult result,
                                          Throwable error) {
        if (!player.isOnline()) {
            return;
        }

        if (error != null) {
            logger.log(Level.WARNING, "Lobby assignment future failed for player " + player.getUniqueId() + ".", error);
            runDistributionFallback(player, join, "FUTURE_EXCEPTION");
            return;
        }

        if (result.success()) {
            String worldName = result.worldName();
            logger.info("Assigned player " + player.getUniqueId() + " to lobby world "
                    + (worldName == null || worldName.isBlank() ? "<unknown>" : worldName) + ".");
            sendAssignmentSuccessFeedback(player, result);
            runSyncDelayed(() -> runPostJoin(player, join), JOIN_ACTION_DELAY_TICKS);
            return;
        }

        if (result.status() == LobbyAssignmentStatus.SKIPPED_NOT_MODE_LOBBY
                || result.status() == LobbyAssignmentStatus.SKIPPED_DISABLED) {
            runLegacyJoinTeleport(player, join);
            return;
        }

        UUID playerId = player.getUniqueId();
        logger.warning("Failed to assign player " + playerId + " to lobby world: "
                + result.status() + " (" + result.reason() + ")");
        sendAssignmentFailureFeedback(player, result);
        runDistributionFallback(player, join, result.reason());
    }

    private void runLegacyJoinTeleport(Player player, JoinSettings join) {
        if (runtimeConfigSupplier.get().spawn().teleportOnJoin() && spawnAvailable.getAsBoolean()) {
            spawnJoinTeleporter.teleportToSpawn(player, SpawnTeleportReason.JOIN)
                    .whenComplete((success, error) -> runSyncDelayed(() -> runPostJoin(player, join),
                            JOIN_ACTION_DELAY_TICKS));
            return;
        }

        runSyncDelayed(() -> runPostJoin(player, join), JOIN_ACTION_DELAY_TICKS);
    }

    private void runDistributionFallback(Player player, JoinSettings join, String reason) {
        RuntimeConfig runtimeConfig = runtimeConfigSupplier.get();
        if (runtimeConfig.server().role() == ServerRole.MODE_LOBBY) {
            logger.warning("Mode lobby assignment failed for player " + player.getUniqueId()
                    + "; redirecting to " + MAIN_HUB_SERVER_ID + " instead of using global spawn fallback: "
                    + reason);
            sendAdminAssignmentFeedback(player, MessageKey.LOBBY_ASSIGNMENT_REDIRECTED,
                    Map.of(MessagePlaceholders.SERVER, MAIN_HUB_SERVER_ID));
            if (messageService != null) {
                messageService.send(player, MessageKey.LOBBY_UNAVAILABLE);
            }
            proxyService.connect(player, MAIN_HUB_SERVER_ID);
            return;
        }

        if (!runtimeConfigSupplier.get().spawn().teleportOnJoin() || !spawnAvailable.getAsBoolean()) {
            logger.warning("Global spawn fallback is disabled for player " + player.getUniqueId()
                    + " after lobby assignment failure: " + reason);
            return;
        }

        logger.warning("Fallback to global spawn for player " + player.getUniqueId() + ".");
        spawnJoinTeleporter.teleportToSpawn(player, SpawnTeleportReason.JOIN).whenComplete((success, error) ->
                runSync(() -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    if (error != null) {
                        logger.log(Level.WARNING, "Global spawn fallback failed for player "
                                + player.getUniqueId() + ".", error);
                        return;
                    }
                    if (!Boolean.TRUE.equals(success)) {
                        logger.warning("Global spawn fallback was unavailable for player " + player.getUniqueId()
                                + ".");
                        return;
                    }
                    runSyncDelayed(() -> runPostJoin(player, join), JOIN_ACTION_DELAY_TICKS);
                }));
    }

    private void sendAssignmentSuccessFeedback(Player player, LobbyAssignmentResult result) {
        if (!canSeeAssignmentFeedback(player)) {
            return;
        }
        sendAdminAssignmentFeedback(player, MessageKey.LOBBY_ASSIGNMENT_ASSIGNED,
                Map.of(MessagePlaceholders.WORLD_NAME, blank(result.worldName())));
        sendAdminAssignmentFeedback(player, MessageKey.LOBBY_ASSIGNMENT_REASON,
                Map.of(MessagePlaceholders.REASON, formatSelectedReason(result)));
        sendAdminAssignmentFeedback(player, MessageKey.LOBBY_ASSIGNMENT_TELEPORT_SUCCESS);
    }

    private void sendAssignmentFailureFeedback(Player player, LobbyAssignmentResult result) {
        if (!canSeeAssignmentFeedback(player)) {
            return;
        }
        sendAssignmentFailureHeadline(player, result);
        if (!result.selectedReason().isBlank() || result.selectedLivePlayers() >= 0) {
            sendAdminAssignmentFeedback(player, MessageKey.LOBBY_ASSIGNMENT_REASON,
                    Map.of(MessagePlaceholders.REASON, formatSelectedReason(result)));
        }
        sendAdminAssignmentFeedback(player, MessageKey.LOBBY_ASSIGNMENT_TELEPORT_STATUS,
                Map.of(MessagePlaceholders.STATUS, result.status().name()));
    }

    private void sendAssignmentFailureHeadline(Player player, LobbyAssignmentResult result) {
        if (result.status() == LobbyAssignmentStatus.NO_AVAILABLE_LOBBY) {
            sendAdminAssignmentFeedback(player, MessageKey.LOBBY_ASSIGNMENT_NO_WORLD,
                    Map.of(MessagePlaceholders.REASON, failureReason(result)));
            return;
        }
        if (result.status() == LobbyAssignmentStatus.SPAWN_UNAVAILABLE && !result.worldName().isBlank()) {
            sendAdminAssignmentFeedback(player, MessageKey.LOBBY_ASSIGNMENT_SPAWN_INVALID, Map.of(
                    MessagePlaceholders.WORLD_NAME, result.worldName(),
                    MessagePlaceholders.REASON, failureReason(result)
            ));
            return;
        }
        if (!result.worldName().isBlank()) {
            sendAdminAssignmentFeedback(player, MessageKey.LOBBY_ASSIGNMENT_FAILED_WORLD, Map.of(
                    MessagePlaceholders.WORLD_NAME, result.worldName(),
                    MessagePlaceholders.REASON, failureReason(result)
            ));
            return;
        }
        sendAdminAssignmentFeedback(player, MessageKey.LOBBY_ASSIGNMENT_FAILED,
                Map.of(MessagePlaceholders.REASON, failureReason(result)));
    }

    private String failureReason(LobbyAssignmentResult result) {
        if ("all-selected-candidates-full".equals(result.selectedReason())) {
            return messageValue(MessageKey.VALUE_REASON_ALL_FULL);
        }
        if ("no-available-candidate".equals(result.selectedReason())) {
            return messageValue(MessageKey.VALUE_REASON_NO_READY_CANDIDATES);
        }
        return translateReason(result.reason());
    }

    private String formatSelectedReason(LobbyAssignmentResult result) {
        String reason = result.selectedReason().isBlank()
                ? translateReason(result.reason())
                : translateReason(result.selectedReason());
        if (result.selectedLivePlayers() < 0 || result.selectedCapacity() < 0) {
            return reason;
        }
        return reason + ", " + result.selectedLivePlayers() + "/" + result.selectedCapacity();
    }

    private void sendAdminAssignmentFeedback(Player player, MessageKey key) {
        sendAdminAssignmentFeedback(player, key, Map.of());
    }

    private void sendAdminAssignmentFeedback(Player player, MessageKey key, Map<String, String> placeholders) {
        if (!canSeeAssignmentFeedback(player)) {
            return;
        }
        assignmentFeedbackSender.send(player, key, placeholders);
    }

    private boolean canSeeAssignmentFeedback(Player player) {
        RuntimeConfig runtimeConfig = runtimeConfigSupplier.get();
        String adminPermission = runtimeConfig.commands().hubcorePermission();
        return hasPermission(player, DEBUG_PERMISSION)
                || (!adminPermission.isBlank() && hasPermission(player, adminPermission));
    }

    private boolean hasPermission(Player player, String permission) {
        try {
            return player.hasPermission(permission);
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private String blank(String value) {
        return value == null || value.isBlank() ? messageValue(MessageKey.VALUE_EMPTY) : value;
    }

    private String translateReason(String reason) {
        if (reason == null || reason.isBlank()) {
            return messageValue(MessageKey.VALUE_EMPTY);
        }
        return switch (reason) {
            case "all-selected-candidates-full" -> messageValue(MessageKey.VALUE_REASON_ALL_FULL);
            case "no-available-candidate" -> messageValue(MessageKey.VALUE_REASON_NO_AVAILABLE_CANDIDATE);
            case "player-offline" -> messageValue(MessageKey.VALUE_REASON_PLAYER_OFFLINE);
            case "distribution-disabled" -> messageValue(MessageKey.VALUE_REASON_DISTRIBUTION_DISABLED);
            case "least-live-players,over-soft-capacity" -> messageValue(MessageKey.VALUE_REASON_LEAST_LIVE_OVER_SOFT);
            case "least-live-players,below-soft-capacity" -> messageValue(MessageKey.VALUE_REASON_LEAST_LIVE_BELOW_SOFT);
            default -> reason;
        };
    }

    private String messageValue(MessageKey key) {
        return runtimeConfigSupplier.get().messages().find(key.path()).orElse(key.path());
    }

    public void handleRespawn(Player player, Location respawnLocation) {
        Objects.requireNonNull(player, "player");
        if (!lobbyLocation.test(respawnLocation)) {
            return;
        }

        runSyncDelayed(() -> {
            if (!player.isOnline() || !lobbyPlayer.test(player)) {
                return;
            }

            JoinSettings join = runtimeConfigSupplier.get().join();
            applyBaseState(player, join);
            player.setGameMode(join.gameMode());

            if (runtimeConfigSupplier.get().spawn().teleportOnRespawn() && spawnAvailable.getAsBoolean()) {
                spawnJoinTeleporter.teleportToSpawn(player, SpawnTeleportReason.RESPAWN);
            }
        }, RESPAWN_TASK_DELAY_TICKS);
    }

    private void runPostJoin(Player player, JoinSettings join) {
        if (!player.isOnline() || !lobbyPlayer.test(player)) {
            return;
        }

        executeJoinActions(player, join);
        hotbarHook.issue(player);
    }

    private void applyBaseState(Player player, JoinSettings join) {
        if (join.heal()) {
            player.setHealth(maxHealth(player));
        }
        if (join.feed()) {
            player.setFoodLevel(MAX_FOOD_LEVEL);
            player.setSaturation(FULL_SATURATION);
        }
        if (join.extinguish()) {
            player.setFireTicks(CLEAR_FIRE_TICKS);
        }
        player.setFallDistance(RESET_FALL_DISTANCE);
    }

    private double maxHealth(Player player) {
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth == null) {
            return DEFAULT_MAX_HEALTH;
        }
        return maxHealth.getValue();
    }

    private void applyOptionalCleanup(Player player, JoinCleanupSettings cleanup) {
        if (cleanup.clearCursor()) {
            player.setItemOnCursor(null);
        }
        if (cleanup.resetExp()) {
            player.setExp(EMPTY_EXP_PROGRESS);
            player.setLevel(EMPTY_EXP_LEVEL);
            player.setTotalExperience(EMPTY_TOTAL_EXP);
        }
        if (cleanup.clearPotionEffects()) {
            for (PotionEffect effect : List.copyOf(player.getActivePotionEffects())) {
                player.removePotionEffect(effect.getType());
            }
        }
    }

    private void clearInventoryIfEnabled(Player player, JoinSettings join) {
        if (join.clearInventory()) {
            player.getInventory().clear();
        }
    }

    private void executeJoinActions(Player player, JoinSettings join) {
        if (join.actions().isEmpty()) {
            return;
        }

        ActionContext context = new ActionContext(
                player,
                messageService,
                proxyService,
                unsupportedMenuActionHandler,
                unsupportedConsoleCommandHandler
        );
        try {
            actionService.executeAll(join.actions(), context);
        } catch (RuntimeException exception) {
            logger.warning("Join actions failed for " + player.getName() + ": " + exception.getMessage());
        }
    }

    private void runSync(Runnable task) {
        scheduler.runTask(task);
    }

    private void runSyncDelayed(Runnable task, long delayTicks) {
        scheduler.runTaskLater(task, delayTicks);
    }
}
