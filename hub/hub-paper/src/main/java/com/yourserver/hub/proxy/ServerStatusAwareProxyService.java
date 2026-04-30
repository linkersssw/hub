package com.yourserver.hub.proxy;

import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.ServerStatusSettings;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.message.MessagePlaceholders;
import com.yourserver.hub.message.MessageService;
import com.yourserver.network.shared.proxy.ProxyServerStatus;
import com.yourserver.network.shared.proxy.ProxyServerStatusEntry;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.Objects;

public final class ServerStatusAwareProxyService implements ProxyService {
    private final ConfigService configService;
    private final MessageService messageService;
    private final ServerStatusCache serverStatusCache;
    private final ProxyService delegate;

    public ServerStatusAwareProxyService(ConfigService configService, MessageService messageService,
                                         ServerStatusCache serverStatusCache, ProxyService delegate) {
        this.configService = Objects.requireNonNull(configService, "configService");
        this.messageService = Objects.requireNonNull(messageService, "messageService");
        this.serverStatusCache = Objects.requireNonNull(serverStatusCache, "serverStatusCache");
        this.delegate = Objects.requireNonNull(delegate, "delegate");
    }

    @Override
    public void connect(Player player, String serverId) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(serverId, "serverId");

        String targetServer = serverId.trim();
        if (targetServer.isEmpty()) {
            delegate.connect(player, serverId);
            return;
        }

        ServerStatusSettings settings = configService.current().serverStatus();
        if (!settings.enabled()) {
            delegate.connect(player, targetServer);
            return;
        }

        ProxyServerStatusEntry status = serverStatusCache.statusOrUnknown(targetServer, settings.staleAfterSeconds());
        MessageKey blockedMessage = blockedMessage(status.status(), settings.click());
        if (blockedMessage == null) {
            delegate.connect(player, targetServer);
            return;
        }

        messageService.send(player, blockedMessage, Map.of(MessagePlaceholders.SERVER, status.serverId()));
    }

    private MessageKey blockedMessage(ProxyServerStatus status, ServerStatusSettings.ClickSettings clickSettings) {
        return switch (status) {
            case ONLINE -> null;
            case OFFLINE -> clickSettings.blockOffline() ? MessageKey.PROXY_BLOCKED_OFFLINE : null;
            case NOT_REGISTERED -> clickSettings.blockNotRegistered()
                    ? MessageKey.PROXY_BLOCKED_NOT_REGISTERED
                    : null;
            case UNKNOWN -> clickSettings.unknownPolicy() == ServerStatusSettings.UnknownPolicy.BLOCK
                    ? MessageKey.PROXY_BLOCKED_UNKNOWN
                    : null;
        };
    }
}
