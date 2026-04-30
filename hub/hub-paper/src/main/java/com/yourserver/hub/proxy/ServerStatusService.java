package com.yourserver.hub.proxy;

import com.yourserver.hub.action.Action;
import com.yourserver.hub.action.type.ProxyConnectAction;
import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.MenuDefinition;
import com.yourserver.hub.config.model.MenuItemDefinition;
import com.yourserver.hub.config.model.ServerStatusSettings;
import com.yourserver.hub.observability.DebugLogger;
import com.yourserver.network.shared.proxy.ProxyServerStatusEntry;
import com.yourserver.network.shared.proxy.ProxyServerStatusRequest;
import com.yourserver.network.shared.proxy.ProxyServerStatusResponse;
import com.yourserver.network.shared.proxy.ProxyTransportCodec;
import com.yourserver.network.shared.proxy.ProxyServerStatus;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class ServerStatusService implements PluginMessageListener, Listener {
    private static final long FIRST_JOIN_REQUEST_DELAY_TICKS = 1L;

    private final JavaPlugin plugin;
    private final ConfigService configService;
    private final ServerStatusCache cache;
    private final DebugLogger debugLogger;
    private final Map<UUID, PendingStatusRequest> pendingRequests = new LinkedHashMap<>();

    private BukkitTask pollTask;
    private long lastSuccessfulUpdateAtMillis;
    private long lastDecodeErrorAtMillis;
    private String lastDecodeError = "";
    private long lastTimeoutAtMillis;
    private String lastTimeout = "";

    public ServerStatusService(JavaPlugin plugin, ConfigService configService, ServerStatusCache cache,
                               DebugLogger debugLogger) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.configService = Objects.requireNonNull(configService, "configService");
        this.cache = Objects.requireNonNull(cache, "cache");
        this.debugLogger = Objects.requireNonNull(debugLogger, "debugLogger");
    }

    public void handleReload() {
        requirePrimaryThread();
        clearPendingRequests();
        restartPolling();
        requestStatuses(null);
    }

    public void shutdown() {
        requirePrimaryThread();
        stopPolling();
        clearPendingRequests();
    }

    public ServerStatusCache cache() {
        return cache;
    }

    public int pendingRequestCount() {
        return pendingRequests.size();
    }

    public List<String> configuredServerIds() {
        return extractServerIdsFromMenus();
    }

    public ServerStatusDiagnosticsSnapshot diagnosticsSnapshot() {
        requirePrimaryThread();
        ServerStatusSettings settings = configService.current().serverStatus();
        List<String> serverIds = extractServerIdsFromMenus();
        List<ServerStatusDiagnosticsEntry> entries = new ArrayList<>();
        Map<String, ServerStatusCache.CachedServerStatus> snapshots = cache.snapshots();
        long nowMillis = now();

        for (String serverId : serverIds) {
            ServerStatusCache.CachedServerStatus cached = snapshots.get(serverId);
            if (cached == null) {
                entries.add(unknownDiagnosticsEntry(serverId, 0L, false));
                continue;
            }

            boolean stale = cached.stale(settings.staleAfterSeconds(), nowMillis);
            if (stale) {
                entries.add(unknownDiagnosticsEntry(serverId, cached.updatedAtMillis(), true));
                continue;
            }

            ProxyServerStatusEntry entry = cached.entry();
            entries.add(new ServerStatusDiagnosticsEntry(
                    entry.serverId(),
                    entry.status(),
                    entry.players(),
                    entry.maxPlayers(),
                    entry.message(),
                    cached.updatedAtMillis(),
                    false
            ));
        }

        return new ServerStatusDiagnosticsSnapshot(
                settings.enabled(),
                settings.channel(),
                settings.updateIntervalSeconds(),
                settings.requestTimeoutMs(),
                settings.staleAfterSeconds(),
                lastSuccessfulUpdateAtMillis,
                serverIds,
                entries,
                pendingRequests.size(),
                lastDecodeErrorAtMillis,
                lastDecodeError,
                lastTimeoutAtMillis,
                lastTimeout
        );
    }

    @Override
    public void onPluginMessageReceived(String channel, Player carrier, byte[] message) {
        byte[] payload = message.clone();
        if (!Bukkit.isPrimaryThread()) {
            plugin.getServer().getScheduler().runTask(plugin, () -> handleStatusResponse(channel, payload));
            return;
        }
        handleStatusResponse(channel, payload);
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (!configService.current().serverStatus().enabled()) {
            return;
        }
        Player player = event.getPlayer();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> requestStatuses(player),
                FIRST_JOIN_REQUEST_DELAY_TICKS);
    }

    private void restartPolling() {
        stopPolling();
        ServerStatusSettings settings = configService.current().serverStatus();
        if (!settings.enabled()) {
            return;
        }

        long intervalTicks = Math.max(1L, settings.updateIntervalSeconds() * 20L);
        pollTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> requestStatuses(null),
                intervalTicks, intervalTicks);
    }

    private void stopPolling() {
        if (pollTask != null) {
            pollTask.cancel();
            pollTask = null;
        }
    }

    private void requestStatuses(Player preferredCarrier) {
        requirePrimaryThread();
        ServerStatusSettings settings = configService.current().serverStatus();
        if (!settings.enabled()) {
            return;
        }

        long nowMillis = now();
        cleanupTimedOutRequests(settings, nowMillis);

        List<String> serverIds = extractServerIdsFromMenus();
        if (serverIds.isEmpty()) {
            return;
        }

        Optional<Player> carrier = resolveCarrier(preferredCarrier);
        if (carrier.isEmpty()) {
            debugLogger.log("Status poll skipped because no online player carrier is available.");
            return;
        }

        int maxServersPerRequest = settings.maxServersPerRequest();
        for (int start = 0; start < serverIds.size(); start += maxServersPerRequest) {
            int end = Math.min(start + maxServersPerRequest, serverIds.size());
            sendStatusRequest(carrier.get(), serverIds.subList(start, end), settings, nowMillis);
        }
    }

    private void sendStatusRequest(Player carrier, List<String> serverIds, ServerStatusSettings settings, long nowMillis) {
        UUID requestId = UUID.randomUUID();
        ProxyServerStatusRequest request;
        byte[] payload;
        try {
            request = new ProxyServerStatusRequest(requestId, serverIds);
            payload = ProxyTransportCodec.encodeStatusRequest(request);
        } catch (IOException | IllegalArgumentException exception) {
            debugLogger.log(() -> "Could not encode status request: " + exception.getMessage());
            return;
        }

        pendingRequests.put(requestId, new PendingStatusRequest(request.serverIds(), nowMillis));
        try {
            carrier.sendPluginMessage(plugin, settings.channel(), payload);
        } catch (RuntimeException exception) {
            pendingRequests.remove(requestId);
            debugLogger.log(() -> "Could not send status request on " + settings.channel()
                    + ": " + exception.getMessage());
        }
    }

    private void handleStatusResponse(String channel, byte[] payload) {
        requirePrimaryThread();
        ServerStatusSettings settings = configService.current().serverStatus();
        if (!settings.enabled() || !settings.channel().equals(channel)) {
            return;
        }

        ProxyServerStatusResponse response;
        try {
            response = ProxyTransportCodec.decodeStatusResponse(payload);
        } catch (IOException exception) {
            lastDecodeErrorAtMillis = now();
            lastDecodeError = exception.getMessage();
            debugLogger.log(() -> "Could not decode status response: " + exception.getMessage());
            return;
        }

        PendingStatusRequest pending = pendingRequests.remove(response.requestId());
        if (pending == null) {
            return;
        }

        cache.update(response.servers());
        markMissingResponseEntriesUnknown(pending.serverIds(), response.servers());
        lastSuccessfulUpdateAtMillis = now();
    }

    private void markMissingResponseEntriesUnknown(List<String> requestedServerIds,
                                                   Collection<ProxyServerStatusEntry> responseEntries) {
        Set<String> respondedServerIds = new LinkedHashSet<>();
        for (ProxyServerStatusEntry entry : responseEntries) {
            respondedServerIds.add(entry.serverId());
        }

        List<String> missingServerIds = new ArrayList<>();
        for (String serverId : requestedServerIds) {
            if (!respondedServerIds.contains(serverId)) {
                missingServerIds.add(serverId);
            }
        }
        if (!missingServerIds.isEmpty()) {
            cache.markUnknown(missingServerIds);
        }
    }

    private void cleanupTimedOutRequests(ServerStatusSettings settings, long nowMillis) {
        List<UUID> timedOutRequestIds = new ArrayList<>();
        for (Map.Entry<UUID, PendingStatusRequest> entry : pendingRequests.entrySet()) {
            if (nowMillis - entry.getValue().createdAtMillis() >= settings.requestTimeoutMs()) {
                timedOutRequestIds.add(entry.getKey());
            }
        }

        for (UUID requestId : timedOutRequestIds) {
            PendingStatusRequest pending = pendingRequests.remove(requestId);
            if (pending != null) {
                cache.markUnknown(pending.serverIds());
                lastTimeoutAtMillis = nowMillis;
                lastTimeout = "request " + requestId + " timed out for " + String.join(", ", pending.serverIds());
            }
        }
    }

    private ServerStatusDiagnosticsEntry unknownDiagnosticsEntry(String serverId, long updatedAtMillis, boolean stale) {
        return new ServerStatusDiagnosticsEntry(
                serverId,
                ProxyServerStatus.UNKNOWN,
                0,
                0,
                "",
                updatedAtMillis,
                stale
        );
    }

    private List<String> extractServerIdsFromMenus() {
        Set<String> serverIds = new LinkedHashSet<>();
        for (MenuDefinition menu : configService.current().menus().menus().values()) {
            for (MenuItemDefinition item : menu.items().values()) {
                for (Action action : item.actions()) {
                    if (action instanceof ProxyConnectAction proxyConnect) {
                        serverIds.add(proxyConnect.serverId());
                    }
                }
            }
        }
        return List.copyOf(serverIds);
    }

    private Optional<Player> resolveCarrier(Player preferredCarrier) {
        if (preferredCarrier != null && preferredCarrier.isOnline()) {
            return Optional.of(preferredCarrier);
        }
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player.isOnline()) {
                return Optional.of(player);
            }
        }
        return Optional.empty();
    }

    private void clearPendingRequests() {
        pendingRequests.clear();
    }

    private void requirePrimaryThread() {
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("ServerStatusService must only run on the primary server thread");
        }
    }

    private long now() {
        return Instant.now().toEpochMilli();
    }

    private record PendingStatusRequest(
            List<String> serverIds,
            long createdAtMillis
    ) {
        private PendingStatusRequest {
            serverIds = List.copyOf(serverIds);
        }
    }
}
