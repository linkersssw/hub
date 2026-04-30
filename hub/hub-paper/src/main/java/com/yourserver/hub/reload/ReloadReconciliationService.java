package com.yourserver.hub.reload;

import com.yourserver.hub.hotbar.HotbarService;
import com.yourserver.hub.menu.MenuService;
import com.yourserver.hub.observability.DebugLogger;
import com.yourserver.hub.protection.ProtectionService;
import com.yourserver.hub.scope.WorldScopeService;
import com.yourserver.hub.visibility.VisibilityService;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class ReloadReconciliationService {
    private final Runnable proxyChannelSync;
    private final Runnable lobbyWorldRegistryRefresh;
    private final Supplier<List<Player>> onlinePlayersSupplier;
    private final Function<Player, Boolean> closeMenuIfOpen;
    private final Runnable protectionReload;
    private final Runnable visibilityReload;
    private final Consumer<Player> applyVisibility;
    private final Predicate<Player> lobbyPlayer;
    private final Consumer<Player> resyncHotbar;
    private final Consumer<Supplier<String>> debugLog;
    private final AtomicLong successfulReloadCount = new AtomicLong();
    private final AtomicLong failedReloadCount = new AtomicLong();
    private final AtomicReference<ReloadStatus> lastReloadStatus = new AtomicReference<>(ReloadStatus.NEVER);
    private final AtomicReference<ReloadReconciliationSummary> lastSummary =
            new AtomicReference<>(ReloadReconciliationSummary.empty());

    public ReloadReconciliationService(JavaPlugin plugin, Runnable proxyChannelSync, Runnable lobbyWorldRegistryRefresh,
                                       WorldScopeService worldScopeService, HotbarService hotbarService,
                                       MenuService menuService, ProtectionService protectionService,
                                       VisibilityService visibilityService, DebugLogger debugLogger) {
        this(
                proxyChannelSync,
                lobbyWorldRegistryRefresh,
                () -> List.copyOf(Objects.requireNonNull(plugin, "plugin").getServer().getOnlinePlayers()),
                Objects.requireNonNull(menuService, "menuService")::closeIfOpen,
                Objects.requireNonNull(protectionService, "protectionService")::handleReload,
                Objects.requireNonNull(visibilityService, "visibilityService")::handleReload,
                visibilityService::applyFor,
                Objects.requireNonNull(worldScopeService, "worldScopeService")::isLobbyPlayer,
                Objects.requireNonNull(hotbarService, "hotbarService")::resync,
                Objects.requireNonNull(debugLogger, "debugLogger")::log
        );
    }

    ReloadReconciliationService(Runnable proxyChannelSync, Runnable lobbyWorldRegistryRefresh,
                                Supplier<List<Player>> onlinePlayersSupplier,
                                Function<Player, Boolean> closeMenuIfOpen,
                                Runnable protectionReload,
                                Runnable visibilityReload,
                                Consumer<Player> applyVisibility,
                                Predicate<Player> lobbyPlayer,
                                Consumer<Player> resyncHotbar,
                                Consumer<Supplier<String>> debugLog) {
        this.proxyChannelSync = Objects.requireNonNull(proxyChannelSync, "proxyChannelSync");
        this.lobbyWorldRegistryRefresh = Objects.requireNonNull(lobbyWorldRegistryRefresh,
                "lobbyWorldRegistryRefresh");
        this.onlinePlayersSupplier = Objects.requireNonNull(onlinePlayersSupplier, "onlinePlayersSupplier");
        this.closeMenuIfOpen = Objects.requireNonNull(closeMenuIfOpen, "closeMenuIfOpen");
        this.protectionReload = Objects.requireNonNull(protectionReload, "protectionReload");
        this.visibilityReload = Objects.requireNonNull(visibilityReload, "visibilityReload");
        this.applyVisibility = Objects.requireNonNull(applyVisibility, "applyVisibility");
        this.lobbyPlayer = Objects.requireNonNull(lobbyPlayer, "lobbyPlayer");
        this.resyncHotbar = Objects.requireNonNull(resyncHotbar, "resyncHotbar");
        this.debugLog = Objects.requireNonNull(debugLog, "debugLog");
    }

    public ReloadReconciliationSummary initializeCurrentRuntime() {
        proxyChannelSync.run();
        ReloadReconciliationSummary summary = reconcileOnlinePlayers();
        debugLog.accept(() -> "Initialized runtime state for " + summary.onlinePlayers()
                + " online players; closed menus=" + summary.closedMenus()
                + ", lobby hotbar resync=" + summary.lobbyPlayersReconciled() + ".");
        return summary;
    }

    public ReloadReconciliationSummary handleSuccessfulReload(long durationMs) {
        proxyChannelSync.run();
        lobbyWorldRegistryRefresh.run();
        ReloadReconciliationSummary summary = reconcileOnlinePlayers();
        long successCount = successfulReloadCount.incrementAndGet();
        lastReloadStatus.set(ReloadStatus.SUCCESS);
        debugLog.accept(() -> "Successful reload #" + successCount + " in " + durationMs
                + "ms; online=" + summary.onlinePlayers()
                + ", menus closed=" + summary.closedMenus()
                + ", visibility applied=" + summary.visibilityPlayersApplied()
                + ", lobby hotbar resync=" + summary.lobbyPlayersReconciled() + ".");
        return summary;
    }

    public void handleFailedReload(long durationMs, int validationErrors) {
        long failureCount = failedReloadCount.incrementAndGet();
        lastReloadStatus.set(ReloadStatus.FAILED);
        debugLog.accept(() -> "Failed reload #" + failureCount + " in " + durationMs
                + "ms with " + validationErrors + " validation error(s); runtime config unchanged.");
    }

    public long successfulReloadCount() {
        return successfulReloadCount.get();
    }

    public long failedReloadCount() {
        return failedReloadCount.get();
    }

    public ReloadReconciliationSummary lastSummary() {
        return lastSummary.get();
    }

    public ReloadStatus lastReloadStatus() {
        return lastReloadStatus.get();
    }

    private ReloadReconciliationSummary reconcileOnlinePlayers() {
        List<Player> onlinePlayers = List.copyOf(onlinePlayersSupplier.get());
        int closedMenus = 0;
        for (Player player : onlinePlayers) {
            if (closeMenuIfOpen.apply(player)) {
                closedMenus++;
            }
        }
        int closedMenuCount = closedMenus;
        debugLog.accept(() -> "Menu reload strategy: safe-close typed open menus (" + closedMenuCount + " closed).");

        protectionReload.run();
        visibilityReload.run();

        int visibilityPlayersApplied = 0;
        int lobbyPlayersReconciled = 0;
        for (Player player : onlinePlayers) {
            applyVisibility.accept(player);
            visibilityPlayersApplied++;

            if (!lobbyPlayer.test(player)) {
                continue;
            }
            resyncHotbar.accept(player);
            lobbyPlayersReconciled++;
        }

        ReloadReconciliationSummary summary = new ReloadReconciliationSummary(
                onlinePlayers.size(),
                lobbyPlayersReconciled,
                visibilityPlayersApplied,
                closedMenus
        );
        lastSummary.set(summary);
        return summary;
    }
}
