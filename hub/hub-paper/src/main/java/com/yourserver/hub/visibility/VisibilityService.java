package com.yourserver.hub.visibility;

import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.message.MessagePlaceholders;
import com.yourserver.hub.message.MessageService;
import com.yourserver.hub.scope.WorldScopeService;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class VisibilityService {
    private final JavaPlugin plugin;
    private final ConfigService configService;
    private final MessageService messageService;
    private final WorldScopeService worldScopeService;
    private final Map<UUID, VisibilityMode> sessionModes = new ConcurrentHashMap<>();
    private final Map<UUID, Long> nextToggleAllowedAt = new ConcurrentHashMap<>();

    public VisibilityService(JavaPlugin plugin, ConfigService configService, MessageService messageService,
                             WorldScopeService worldScopeService) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.configService = Objects.requireNonNull(configService, "configService");
        this.messageService = Objects.requireNonNull(messageService, "messageService");
        this.worldScopeService = Objects.requireNonNull(worldScopeService, "worldScopeService");
    }

    public VisibilityMode getMode(Player player) {
        Objects.requireNonNull(player, "player");
        if (!configService.current().visibility().enabled()) {
            return VisibilityMode.SHOWN;
        }
        return sessionModes.getOrDefault(player.getUniqueId(), configService.current().visibility().defaultMode());
    }

    public void toggle(Player player) {
        Objects.requireNonNull(player, "player");

        if (!configService.current().visibility().enabled()) {
            applyFor(player);
            return;
        }
        if (!tryAcquireToggle(player)) {
            return;
        }

        VisibilityMode nextMode = getMode(player) == VisibilityMode.HIDDEN
                ? VisibilityMode.SHOWN
                : VisibilityMode.HIDDEN;
        storeMode(player, nextMode);
        applyFor(player);
        messageService.send(player, nextMode == VisibilityMode.HIDDEN
                ? MessageKey.VISIBILITY_HIDDEN
                : MessageKey.VISIBILITY_SHOWN);
    }

    public void applyFor(Player viewer) {
        Objects.requireNonNull(viewer, "viewer");
        if (!viewer.isOnline()) {
            return;
        }
        normalizeStoredMode(viewer);

        for (Player target : plugin.getServer().getOnlinePlayers()) {
            updateViewerForTarget(viewer, target);
        }
    }

    public void handleJoin(Player joined) {
        Objects.requireNonNull(joined, "joined");
        refreshPlayerVisibility(joined);
    }

    public void handleQuit(Player quitting) {
        Objects.requireNonNull(quitting, "quitting");
        sessionModes.remove(quitting.getUniqueId());
        nextToggleAllowedAt.remove(quitting.getUniqueId());
        showTargetToAll(quitting);
    }

    public void handleWorldChange(Player player) {
        Objects.requireNonNull(player, "player");
        refreshPlayerVisibility(player);
    }

    public void clear(Player player) {
        Objects.requireNonNull(player, "player");
        sessionModes.remove(player.getUniqueId());
        nextToggleAllowedAt.remove(player.getUniqueId());
        if (player.isOnline()) {
            applyFor(player);
        }
    }

    public void handleReload() {
        nextToggleAllowedAt.clear();
    }

    private void refreshPlayerVisibility(Player player) {
        if (!player.isOnline()) {
            return;
        }

        applyFor(player);
        for (Player viewer : plugin.getServer().getOnlinePlayers()) {
            updateViewerForTarget(viewer, player);
        }
    }

    private void showTargetToAll(Player target) {
        for (Player viewer : plugin.getServer().getOnlinePlayers()) {
            if (viewer.equals(target)) {
                continue;
            }
            viewer.showPlayer(plugin, target);
        }
    }

    private void updateViewerForTarget(Player viewer, Player target) {
        if (!viewer.isOnline() || !target.isOnline() || viewer.equals(target)) {
            return;
        }

        if (shouldHide(viewer, target)) {
            viewer.hidePlayer(plugin, target);
            return;
        }
        viewer.showPlayer(plugin, target);
    }

    private boolean shouldHide(Player viewer, Player target) {
        return configService.current().visibility().enabled()
                && getMode(viewer) == VisibilityMode.HIDDEN
                && worldScopeService.isLobbyPlayer(viewer)
                && worldScopeService.isLobbyPlayer(target);
    }

    private void storeMode(Player player, VisibilityMode mode) {
        if (mode == configService.current().visibility().defaultMode()) {
            sessionModes.remove(player.getUniqueId());
            return;
        }
        sessionModes.put(player.getUniqueId(), mode);
    }

    private void normalizeStoredMode(Player player) {
        VisibilityMode storedMode = sessionModes.get(player.getUniqueId());
        if (storedMode == null) {
            return;
        }
        if (!configService.current().visibility().enabled()
                || storedMode == configService.current().visibility().defaultMode()) {
            sessionModes.remove(player.getUniqueId());
        }
    }

    private boolean tryAcquireToggle(Player player) {
        int cooldownMs = configService.current().visibility().toggleCooldownMs();
        if (cooldownMs <= 0) {
            return true;
        }

        long now = System.currentTimeMillis();
        long nextAllowed = nextToggleAllowedAt.getOrDefault(player.getUniqueId(), 0L);
        if (nextAllowed > now) {
            long remainingMs = nextAllowed - now;
            messageService.send(player, MessageKey.VISIBILITY_COOLDOWN, Map.of(
                    MessagePlaceholders.SECONDS, formatRemainingSeconds(remainingMs),
                    MessagePlaceholders.TIME, Long.toString((remainingMs + 999L) / 1000L)
            ));
            return false;
        }

        nextToggleAllowedAt.put(player.getUniqueId(), now + cooldownMs);
        return true;
    }

    private String formatRemainingSeconds(long remainingMs) {
        return Long.toString(Math.max(1L, (remainingMs + 999L) / 1000L));
    }
}
