package com.yourserver.hub.protection;

import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.RuntimeConfig;
import com.yourserver.hub.config.model.ServerRole;
import com.yourserver.hub.hotbar.HotbarService;
import com.yourserver.hub.lobby.LobbyWorldCandidate;
import com.yourserver.hub.lobby.LobbyWorldState;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.message.MessageService;
import com.yourserver.hub.scope.WorldScopeService;
import com.yourserver.hub.spawn.SpawnService;
import com.yourserver.hub.spawn.SpawnTeleportReason;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.logging.Logger;

public final class ProtectionService {
    private final ConfigService configService;
    private final MessageService messageService;
    private final WorldScopeService worldScopeService;
    private final SpawnService spawnService;
    private final HotbarService hotbarService;
    private final ProtectionMessageCooldown messageCooldown;
    private final Supplier<List<LobbyWorldCandidate>> lobbyWorldCandidatesSupplier;
    private final Logger logger;
    private final Set<UUID> pendingVoidRescues = ConcurrentHashMap.newKeySet();

    public ProtectionService(ConfigService configService, MessageService messageService,
                             WorldScopeService worldScopeService, SpawnService spawnService,
                             HotbarService hotbarService, Supplier<List<LobbyWorldCandidate>> lobbyWorldCandidatesSupplier,
                             Logger logger) {
        this(configService, messageService, worldScopeService, spawnService, hotbarService,
                new ProtectionMessageCooldown(), lobbyWorldCandidatesSupplier, logger);
    }

    ProtectionService(ConfigService configService, MessageService messageService,
                      WorldScopeService worldScopeService, SpawnService spawnService,
                      HotbarService hotbarService, ProtectionMessageCooldown messageCooldown,
                      Supplier<List<LobbyWorldCandidate>> lobbyWorldCandidatesSupplier, Logger logger) {
        this.configService = Objects.requireNonNull(configService, "configService");
        this.messageService = Objects.requireNonNull(messageService, "messageService");
        this.worldScopeService = Objects.requireNonNull(worldScopeService, "worldScopeService");
        this.spawnService = Objects.requireNonNull(spawnService, "spawnService");
        this.hotbarService = Objects.requireNonNull(hotbarService, "hotbarService");
        this.messageCooldown = Objects.requireNonNull(messageCooldown, "messageCooldown");
        this.lobbyWorldCandidatesSupplier = Objects.requireNonNull(lobbyWorldCandidatesSupplier,
                "lobbyWorldCandidatesSupplier");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    public boolean shouldCancel(Player player, ProtectionRule rule) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(rule, "rule");

        return isProtectedWorld(player.getWorld())
                && rule.enabled(configService.current().protection())
                && !isBypassed(player, rule);
    }

    public boolean shouldCancel(World world, ProtectionRule rule) {
        Objects.requireNonNull(rule, "rule");
        return isProtectedWorld(world)
                && rule.enabled(configService.current().protection());
    }

    public boolean shouldCancel(Location location, ProtectionRule rule) {
        return location != null && shouldCancel(location.getWorld(), rule);
    }

    public boolean shouldCancelBlockInteract(Player player, Action action, ItemStack usedItem) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(action, "action");

        if (isAlwaysAllowedBlockInteraction(action, usedItem) || !isProtectedBlockInteraction(action)) {
            return false;
        }
        return shouldCancel(player, ProtectionRule.BLOCK_INTERACT);
    }

    public boolean handleVoidRescue(Player player) {
        Objects.requireNonNull(player, "player");

        if (!isProtectedWorld(player.getWorld())
                || !configService.current().spawn().voidRescue()
                || !spawnService.hasSpawn()) {
            return false;
        }

        UUID playerId = player.getUniqueId();
        if (!pendingVoidRescues.add(playerId)) {
            return true;
        }

        spawnService.teleportToWorldSpawn(player, player.getWorld(), SpawnTeleportReason.VOID_RESCUE)
                .whenComplete((success, error) -> pendingVoidRescues.remove(playerId));
        return true;
    }

    public void handleViolation(Player player, ProtectionRule rule) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(rule, "rule");

        if (!messageCooldown.tryAcquire(player, rule, configService.current().protection().messageCooldownMs())) {
            return;
        }
        messageService.send(player, MessageKey.PROTECTION_BLOCKED);
    }

    public boolean isBypassed(Player player, ProtectionRule rule) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(rule, "rule");

        if (!rule.bypassable()) {
            return false;
        }
        return player.hasPermission(ProtectionRule.GLOBAL_BYPASS_PERMISSION)
                || player.hasPermission(rule.bypassPermission());
    }

    public void clearState(Player player) {
        Objects.requireNonNull(player, "player");
        pendingVoidRescues.remove(player.getUniqueId());
        messageCooldown.clear(player);
    }

    public void handleReload() {
        messageCooldown.clearAll();
        applyRuntimeWorldProtection();
    }

    public void applyRuntimeWorldProtection() {
        RuntimeConfig runtimeConfig = configService.current();
        if (runtimeConfig.server().role() != ServerRole.MODE_LOBBY
                || !runtimeConfig.lobbyDistribution().enabled()) {
            return;
        }

        for (LobbyWorldCandidate candidate : lobbyWorldCandidatesSupplier.get()) {
            World world = candidate.world();
            if (world == null || !protectableCandidate(candidate)) {
                continue;
            }
            applyWorldRules(world);
            cleanupMobs(world);
        }
    }

    private boolean isProtectedWorld(World world) {
        if (world == null) {
            return false;
        }

        RuntimeConfig runtimeConfig = configService.current();
        if (runtimeConfig.server().role() == ServerRole.MODE_LOBBY
                && runtimeConfig.lobbyDistribution().enabled()) {
            return lobbyWorldCandidatesSupplier.get().stream()
                    .filter(this::protectableCandidate)
                    .map(LobbyWorldCandidate::world)
                    .filter(Objects::nonNull)
                    .map(World::getName)
                    .anyMatch(world.getName()::equals);
        }
        return worldScopeService.isLobbyWorld(world);
    }

    private boolean protectableCandidate(LobbyWorldCandidate candidate) {
        return candidate.state() == LobbyWorldState.LOADED
                || candidate.state() == LobbyWorldState.DRAINING
                || candidate.state() == LobbyWorldState.SPAWN_INVALID;
    }

    private void applyWorldRules(World world) {
        if (configService.current().protection().mobSpawn()) {
            applyBooleanGameRule(world, "doMobSpawning", false);
            applyBooleanGameRule(world, "mobGriefing", false);
            applyBooleanGameRule(world, "disableRaids", true);
            applyBooleanGameRule(world, "doInsomnia", false);
        }
        if (configService.current().protection().weather()) {
            applyBooleanGameRule(world, "doWeatherCycle", false);
        }
    }

    private void applyBooleanGameRule(World world, String name, boolean value) {
        GameRule<Boolean> gameRule = GameRule.getByName(name);
        if (gameRule == null) {
            return;
        }
        try {
            world.setGameRule(gameRule, value);
        } catch (RuntimeException exception) {
            logger.warning("Could not apply gamerule " + name + "=" + value
                    + " to lobby world '" + world.getName() + "': " + exception.getMessage());
        }
    }

    private void cleanupMobs(World world) {
        if (!configService.current().protection().mobSpawn()) {
            return;
        }
        int removed = 0;
        for (Entity entity : world.getEntities()) {
            if (!(entity instanceof Mob) || entity instanceof Player) {
                continue;
            }
            entity.remove();
            removed++;
        }
        if (removed > 0) {
            logger.info("Removed " + removed + " existing mobs from protected lobby world '" + world.getName() + "'.");
        }
    }

    private boolean isAlwaysAllowedBlockInteraction(Action action, ItemStack usedItem) {
        return action == Action.PHYSICAL
                || action == Action.RIGHT_CLICK_BLOCK && hotbarService.isManagedItem(usedItem);
    }

    private boolean isProtectedBlockInteraction(Action action) {
        return action == Action.LEFT_CLICK_BLOCK
                || action == Action.RIGHT_CLICK_BLOCK;
    }
}
