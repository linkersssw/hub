package com.yourserver.hub.proxy;

import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.message.MessagePlaceholders;
import com.yourserver.hub.message.MessageService;
import com.yourserver.network.shared.proxy.ProxyConnectRequest;
import com.yourserver.network.shared.proxy.ProxyConnectResponse;
import com.yourserver.network.shared.proxy.ProxyConnectStatus;
import com.yourserver.network.shared.proxy.ProxyTransportCodec;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class VelocityProxyService implements ProxyService, PluginMessageListener, Listener {
    private final JavaPlugin plugin;
    private final ConfigService configService;
    private final MessageService messageService;
    private final Map<UUID, PendingProxyRequest> pendingRequests = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> pendingRequestByPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, Long> nextConnectAllowedAt = new ConcurrentHashMap<>();

    public VelocityProxyService(JavaPlugin plugin, ConfigService configService, MessageService messageService) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.configService = Objects.requireNonNull(configService, "configService");
        this.messageService = Objects.requireNonNull(messageService, "messageService");
    }

    @Override
    public void connect(Player player, String serverId) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(serverId, "serverId");

        String targetServer = serverId.trim();
        if (!player.isOnline() || targetServer.isEmpty()) {
            messageService.send(player, MessageKey.PROXY_UNAVAILABLE);
            return;
        }

        UUID playerId = player.getUniqueId();
        if (pendingRequestByPlayer.containsKey(playerId)) {
            messageService.send(player, MessageKey.PROXY_ALREADY_CONNECTING,
                    Map.of(MessagePlaceholders.SERVER, targetServer));
            return;
        }

        long now = System.currentTimeMillis();
        long remainingCooldownMs = remainingConnectCooldownMs(playerId, now);
        if (remainingCooldownMs > 0) {
            messageService.send(player, MessageKey.PROXY_CONNECT_COOLDOWN,
                    cooldownPlaceholders(targetServer, remainingCooldownMs));
            return;
        }

        UUID requestId = UUID.randomUUID();
        ProxyConnectRequest request = new ProxyConnectRequest(requestId, playerId, targetServer);
        byte[] payload;
        try {
            payload = ProxyTransportCodec.encodeRequest(request);
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not encode proxy connect request: " + exception.getMessage());
            messageService.send(player, MessageKey.PROXY_UNAVAILABLE);
            return;
        }
        if (pendingRequestByPlayer.putIfAbsent(playerId, requestId) != null) {
            messageService.send(player, MessageKey.PROXY_ALREADY_CONNECTING,
                    Map.of(MessagePlaceholders.SERVER, targetServer));
            return;
        }
        markConnectCooldown(playerId, now);

        BukkitTask timeoutTask = scheduleTimeout(requestId, playerId, targetServer);
        pendingRequests.put(requestId, new PendingProxyRequest(
                playerId,
                targetServer,
                Instant.now().toEpochMilli(),
                timeoutTask
        ));
        messageService.send(player, MessageKey.PROXY_CONNECTING, Map.of(MessagePlaceholders.SERVER, targetServer));
        try {
            player.sendPluginMessage(plugin, configService.current().proxy().channel(), payload);
        } catch (RuntimeException exception) {
            PendingProxyRequest pending = removePending(requestId);
            if (pending != null) {
                pending.timeoutTask().cancel();
            }
            plugin.getLogger().warning("Could not send proxy connect request: " + exception.getMessage());
            messageService.send(player, MessageKey.PROXY_UNAVAILABLE,
                    Map.of(MessagePlaceholders.SERVER, targetServer));
        }
    }

    @Override
    public void onPluginMessageReceived(String channel, Player carrier, byte[] message) {
        if (!channel.equals(configService.current().proxy().channel())) {
            return;
        }

        ProxyConnectResponse response;
        try {
            response = ProxyTransportCodec.decodeResponse(message);
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not decode proxy connect response: " + exception.getMessage());
            return;
        }

        PendingProxyRequest pending = removePending(response.requestId());
        if (pending == null) {
            return;
        }
        pending.timeoutTask().cancel();

        Player player = plugin.getServer().getPlayer(pending.playerId());
        if (player == null || !player.isOnline()) {
            return;
        }

        if (response.status() == ProxyConnectStatus.SUCCESS) {
            return;
        }

        if (response.status() == ProxyConnectStatus.ALREADY_CONNECTED) {
            nextConnectAllowedAt.remove(player.getUniqueId());
            sendFailure(player, pending.targetServer(), response.status());
            return;
        }

        plugin.getLogger().warning("Proxy connect failed for " + player.getName()
                + " -> " + pending.targetServer() + ": " + response.status()
                + (response.message().isBlank() ? "" : " (" + response.message() + ")"));
        sendFailure(player, pending.targetServer(), response.status());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        nextConnectAllowedAt.remove(playerId);
        for (Map.Entry<UUID, PendingProxyRequest> entry : pendingRequests.entrySet()) {
            PendingProxyRequest pending = entry.getValue();
            if (!pending.playerId().equals(playerId)) {
                continue;
            }
            PendingProxyRequest removed = removePending(entry.getKey());
            if (removed != null) {
                removed.timeoutTask().cancel();
            }
        }
    }

    public void shutdown() {
        for (PendingProxyRequest pending : pendingRequests.values()) {
            pending.timeoutTask().cancel();
        }
        pendingRequests.clear();
        pendingRequestByPlayer.clear();
        nextConnectAllowedAt.clear();
    }

    public ProxyTransportState transportState() {
        return pendingRequests.isEmpty() ? ProxyTransportState.READY : ProxyTransportState.ACTIVE;
    }

    public int pendingRequestCount() {
        return pendingRequests.size();
    }

    private BukkitTask scheduleTimeout(UUID requestId, UUID playerId, String targetServer) {
        long timeoutTicks = Math.max(1L, (configService.current().proxy().requestTimeoutMs() + 49L) / 50L);
        return plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            PendingProxyRequest pending = removePending(requestId);
            if (pending == null) {
                return;
            }
            Player player = plugin.getServer().getPlayer(playerId);
            if (player != null && player.isOnline()) {
                sendFailure(player, targetServer, ProxyConnectStatus.TIMEOUT);
            }
        }, timeoutTicks);
    }

    private PendingProxyRequest removePending(UUID requestId) {
        PendingProxyRequest pending = pendingRequests.remove(requestId);
        if (pending != null) {
            pendingRequestByPlayer.remove(pending.playerId(), requestId);
        }
        return pending;
    }

    private long remainingConnectCooldownMs(UUID playerId, long now) {
        int cooldownMs = configService.current().proxy().connectCooldownMs();
        if (cooldownMs <= 0) {
            return 0L;
        }
        long nextAllowed = nextConnectAllowedAt.getOrDefault(playerId, 0L);
        if (nextAllowed <= now) {
            nextConnectAllowedAt.remove(playerId, nextAllowed);
            return 0L;
        }
        return nextAllowed - now;
    }

    private void markConnectCooldown(UUID playerId, long now) {
        int cooldownMs = configService.current().proxy().connectCooldownMs();
        if (cooldownMs <= 0) {
            nextConnectAllowedAt.remove(playerId);
            return;
        }
        nextConnectAllowedAt.put(playerId, now + cooldownMs);
    }

    private Map<String, String> cooldownPlaceholders(String targetServer, long remainingMs) {
        String seconds = Long.toString(Math.max(1L, (remainingMs + 999L) / 1000L));
        return Map.of(
                MessagePlaceholders.SERVER, targetServer,
                MessagePlaceholders.SECONDS, seconds,
                MessagePlaceholders.TIME, seconds
        );
    }

    private void sendFailure(Player player, String targetServer, ProxyConnectStatus status) {
        MessageKey key = failureMessageKey(status);
        if (key == null) {
            return;
        }
        messageService.send(player, key,
                Map.of(MessagePlaceholders.SERVER, targetServer));
    }

    static MessageKey failureMessageKey(ProxyConnectStatus status) {
        return switch (status) {
            case ALREADY_CONNECTED -> MessageKey.PROXY_ALREADY_CONNECTED;
            case UNKNOWN_SERVER -> MessageKey.PROXY_UNKNOWN_SERVER;
            case SERVER_OFFLINE -> MessageKey.PROXY_SERVER_OFFLINE;
            case PLAYER_NOT_FOUND -> MessageKey.PROXY_PLAYER_NOT_FOUND;
            case TIMEOUT -> MessageKey.PROXY_TIMEOUT;
            case PROXY_UNAVAILABLE -> MessageKey.PROXY_UNAVAILABLE;
            case GENERIC_ERROR -> MessageKey.PROXY_ERROR;
            case SUCCESS -> null;
        };
    }

    private record PendingProxyRequest(
            UUID playerId,
            String targetServer,
            long createdAtMillis,
            BukkitTask timeoutTask
    ) {
    }
}
