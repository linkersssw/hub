package com.yourserver.hub.proxy;

import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.message.MessagePlaceholders;
import com.yourserver.hub.message.MessageService;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.Objects;

public final class BungeeCompatProxyService implements ProxyService {
    private static final String CONNECT_SUBCHANNEL = "Connect";

    private final JavaPlugin plugin;
    private final ConfigService configService;
    private final MessageService messageService;

    public BungeeCompatProxyService(JavaPlugin plugin, ConfigService configService, MessageService messageService) {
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

        try {
            player.sendPluginMessage(plugin, configService.current().proxy().fallback().channel(),
                    encodeConnectPayload(targetServer));
            messageService.send(player, MessageKey.PROXY_CONNECTING,
                    Map.of(MessagePlaceholders.SERVER, targetServer));
        } catch (IOException | RuntimeException exception) {
            plugin.getLogger().warning("Could not send Bungee-compatible connect request: " + exception.getMessage());
            messageService.send(player, MessageKey.PROXY_UNAVAILABLE,
                    Map.of(MessagePlaceholders.SERVER, targetServer));
        }
    }

    private byte[] encodeConnectPayload(String targetServer) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeUTF(CONNECT_SUBCHANNEL);
            output.writeUTF(targetServer);
        }
        return bytes.toByteArray();
    }
}
