package com.yourserver.network.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.proxy.ConnectionRequestBuilder;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import com.velocitypowered.api.proxy.server.PingOptions;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerPing;
import com.yourserver.network.shared.proxy.ProxyChannels;
import com.yourserver.network.shared.proxy.ProxyConnectRequest;
import com.yourserver.network.shared.proxy.ProxyConnectResponse;
import com.yourserver.network.shared.proxy.ProxyConnectStatus;
import com.yourserver.network.shared.proxy.ProxyServerStatus;
import com.yourserver.network.shared.proxy.ProxyServerStatusEntry;
import com.yourserver.network.shared.proxy.ProxyServerStatusRequest;
import com.yourserver.network.shared.proxy.ProxyServerStatusResponse;
import com.yourserver.network.shared.proxy.ProxyTransportCodec;
import org.slf4j.Logger;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@Plugin(
        id = "network-velocity",
        name = "Network Velocity Core",
        version = "0.1.1-SNAPSHOT",
        authors = {"yourserver"}
)
public final class NetworkVelocityPlugin {
    private static final Duration STATUS_PING_TIMEOUT = Duration.ofSeconds(2);

    private final ProxyServer proxyServer;
    private final Logger logger;
    private final MinecraftChannelIdentifier connectChannel;
    private final MinecraftChannelIdentifier statusChannel;

    @Inject
    public NetworkVelocityPlugin(ProxyServer proxyServer, Logger logger) {
        this.proxyServer = proxyServer;
        this.logger = logger;
        this.connectChannel = MinecraftChannelIdentifier.from(ProxyChannels.CONNECT_CHANNEL);
        this.statusChannel = MinecraftChannelIdentifier.from(ProxyChannels.STATUS_CHANNEL);
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        proxyServer.getChannelRegistrar().register(connectChannel);
        proxyServer.getChannelRegistrar().register(statusChannel);
        logger.info("Network Velocity core enabled. Proxy channels: {}, {}",
                ProxyChannels.CONNECT_CHANNEL, ProxyChannels.STATUS_CHANNEL);
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        proxyServer.getChannelRegistrar().unregister(connectChannel);
        proxyServer.getChannelRegistrar().unregister(statusChannel);
        logger.info("Network Velocity core disabled.");
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (event.getIdentifier().equals(connectChannel)) {
            handleConnectRequest(event);
            return;
        }
        if (event.getIdentifier().equals(statusChannel)) {
            handleStatusRequest(event);
        }
    }

    private void handleConnectRequest(PluginMessageEvent event) {
        event.setResult(PluginMessageEvent.ForwardResult.handled());

        if (!(event.getSource() instanceof ServerConnection source)) {
            return;
        }

        ProxyConnectRequest request;
        try {
            request = ProxyTransportCodec.decodeRequest(event.getData());
        } catch (IOException exception) {
            logger.warn("Could not decode proxy connect request from {}: {}",
                    source.getServerInfo().getName(), exception.getMessage());
            return;
        }

        Player player = source.getPlayer();
        if (!player.getUniqueId().equals(request.playerId())) {
            sendResponse(source, new ProxyConnectResponse(
                    request.requestId(),
                    ProxyConnectStatus.PLAYER_NOT_FOUND,
                    ""
            ));
            return;
        }

        Optional<RegisteredServer> targetServer = proxyServer.getServer(request.targetServer());
        if (targetServer.isEmpty()) {
            sendResponse(source, new ProxyConnectResponse(
                    request.requestId(),
                    ProxyConnectStatus.UNKNOWN_SERVER,
                    ""
            ));
            return;
        }

        player.createConnectionRequest(targetServer.get()).connect()
                .whenComplete((result, error) -> handleConnectResult(source, request, result, error));
    }

    private void handleStatusRequest(PluginMessageEvent event) {
        event.setResult(PluginMessageEvent.ForwardResult.handled());

        if (!(event.getSource() instanceof ServerConnection source)) {
            return;
        }

        ProxyServerStatusRequest request;
        try {
            request = ProxyTransportCodec.decodeStatusRequest(event.getData());
        } catch (IOException exception) {
            logger.warn("Could not decode proxy status request from {}: {}",
                    source.getServerInfo().getName(), exception.getMessage());
            return;
        }

        List<StatusLookup> lookups = new ArrayList<>(request.serverIds().size());
        for (String serverId : request.serverIds()) {
            lookups.add(new StatusLookup(serverId, resolveStatus(serverId)));
        }

        CompletableFuture<?>[] futures = lookups.stream()
                .map(StatusLookup::future)
                .toArray(CompletableFuture[]::new);
        CompletableFuture.allOf(futures)
                .whenComplete((ignored, error) -> sendStatusResponse(source, request.requestId(), lookups));
    }

    private CompletableFuture<ProxyServerStatusEntry> resolveStatus(String serverId) {
        Optional<RegisteredServer> server = proxyServer.getServer(serverId);
        if (server.isEmpty()) {
            return CompletableFuture.completedFuture(new ProxyServerStatusEntry(
                    serverId,
                    ProxyServerStatus.NOT_REGISTERED,
                    0,
                    0,
                    "Server not registered in Velocity"
            ));
        }

        RegisteredServer registeredServer = server.get();
        PingOptions pingOptions = PingOptions.builder()
                .timeout(STATUS_PING_TIMEOUT)
                .build();
        try {
            return registeredServer.ping(pingOptions).handle((ping, error) -> {
                if (error != null || ping == null) {
                    return new ProxyServerStatusEntry(serverId, ProxyServerStatus.OFFLINE, 0, 0, "");
                }
                return onlineStatus(serverId, registeredServer, ping);
            });
        } catch (RuntimeException exception) {
            return CompletableFuture.completedFuture(
                    new ProxyServerStatusEntry(serverId, ProxyServerStatus.OFFLINE, 0, 0, "")
            );
        }
    }

    private ProxyServerStatusEntry onlineStatus(String serverId, RegisteredServer registeredServer, ServerPing ping) {
        int players = registeredServer.getPlayersConnected().size();
        int maxPlayers = ping.getPlayers().map(ServerPing.Players::getMax).orElse(0);
        if (maxPlayers > 0 && players > maxPlayers) {
            maxPlayers = players;
        }
        return new ProxyServerStatusEntry(serverId, ProxyServerStatus.ONLINE, players, maxPlayers, "");
    }

    private void sendStatusResponse(ServerConnection source, UUID requestId, List<StatusLookup> lookups) {
        List<ProxyServerStatusEntry> entries = new ArrayList<>(lookups.size());
        for (StatusLookup lookup : lookups) {
            entries.add(completedStatus(lookup));
        }

        ProxyServerStatusResponse response = new ProxyServerStatusResponse(requestId, entries);
        try {
            boolean sent = source.sendPluginMessage(statusChannel, ProxyTransportCodec.encodeStatusResponse(response));
            if (!sent) {
                logger.warn("Could not send proxy status response to {}", source.getServerInfo().getName());
            }
        } catch (IOException exception) {
            logger.warn("Could not encode proxy status response: {}", exception.getMessage());
        }
    }

    private ProxyServerStatusEntry completedStatus(StatusLookup lookup) {
        try {
            ProxyServerStatusEntry entry = lookup.future().getNow(null);
            if (entry != null) {
                return entry;
            }
        } catch (RuntimeException exception) {
            // Fall through to UNKNOWN so one failed lookup does not drop the whole response.
        }
        return new ProxyServerStatusEntry(lookup.serverId(), ProxyServerStatus.UNKNOWN, 0, 0, "");
    }

    private void handleConnectResult(ServerConnection source, ProxyConnectRequest request,
                                     ConnectionRequestBuilder.Result result, Throwable error) {
        if (error != null) {
            sendResponse(source, new ProxyConnectResponse(
                    request.requestId(),
                    ProxyConnectStatus.SERVER_OFFLINE,
                    error.getMessage()
            ));
            return;
        }

        ProxyConnectStatus status = mapStatus(result);
        if (status == ProxyConnectStatus.SUCCESS) {
            sendResponse(source, new ProxyConnectResponse(
                    request.requestId(),
                    ProxyConnectStatus.SUCCESS,
                    ""
            ));
            return;
        }

        sendResponse(source, new ProxyConnectResponse(
                request.requestId(),
                status,
                result.getStatus().name()
        ));
    }

    private ProxyConnectStatus mapStatus(ConnectionRequestBuilder.Result result) {
        return mapStatus(result.getStatus(), result.isSuccessful());
    }

    static ProxyConnectStatus mapStatus(ConnectionRequestBuilder.Status status, boolean successful) {
        if (successful && status != ConnectionRequestBuilder.Status.ALREADY_CONNECTED) {
            return ProxyConnectStatus.SUCCESS;
        }
        return switch (status) {
            case SUCCESS -> ProxyConnectStatus.SUCCESS;
            case ALREADY_CONNECTED -> ProxyConnectStatus.ALREADY_CONNECTED;
            case SERVER_DISCONNECTED -> ProxyConnectStatus.SERVER_OFFLINE;
            case CONNECTION_IN_PROGRESS, CONNECTION_CANCELLED -> ProxyConnectStatus.PROXY_UNAVAILABLE;
        };
    }

    private void sendResponse(ServerConnection source, ProxyConnectResponse response) {
        try {
            boolean sent = source.sendPluginMessage(connectChannel, ProxyTransportCodec.encodeResponse(response));
            if (!sent) {
                logger.warn("Could not send proxy response {} to {}",
                        response.status(), source.getServerInfo().getName());
            }
        } catch (IOException exception) {
            logger.warn("Could not encode proxy response {}: {}", response.status(), exception.getMessage());
        }
    }

    private record StatusLookup(
            String serverId,
            CompletableFuture<ProxyServerStatusEntry> future
    ) {
    }
}
