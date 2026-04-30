package com.yourserver.hub.command;

import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.ServerRole;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.message.MessageService;
import com.yourserver.hub.proxy.ProxyService;
import com.yourserver.hub.spawn.SpawnService;
import com.yourserver.hub.spawn.SpawnTeleportReason;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class HubCommand implements CommandExecutor {
    private final JavaPlugin plugin;
    private final ConfigService configService;
    private final MessageService messageService;
    private final SpawnService spawnService;
    private final ProxyService proxyService;

    public HubCommand(JavaPlugin plugin, ConfigService configService, MessageService messageService,
                      SpawnService spawnService, ProxyService proxyService) {
        this.plugin = plugin;
        this.configService = configService;
        this.messageService = messageService;
        this.spawnService = spawnService;
        this.proxyService = proxyService;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!hasAccess(sender)) {
            messageService.send(sender, MessageKey.GENERAL_NO_PERMISSION);
            return true;
        }
        if (!(sender instanceof Player player)) {
            messageService.send(sender, MessageKey.GENERAL_PLAYER_ONLY);
            return true;
        }
        if (configService.current().server().role() == ServerRole.MODE_LOBBY) {
            String targetServer = configService.current().commands().hubModeLobbyTargetServer();
            if (targetServer == null || targetServer.isBlank()) {
                messageService.send(player, MessageKey.PROXY_UNAVAILABLE);
                return true;
            }
            proxyService.connect(player, targetServer);
            return true;
        }
        if (!spawnService.hasSpawn()) {
            messageService.send(sender, MessageKey.SPAWN_NOT_SET);
            return true;
        }

        spawnService.teleportToSpawn(player, SpawnTeleportReason.COMMAND)
                .thenAccept(success -> plugin.getServer().getScheduler().runTask(plugin, () -> {
                    if (!success) {
                        messageService.send(player, MessageKey.SPAWN_TELEPORT_FAILED);
                    }
                }));
        return true;
    }

    private boolean hasAccess(CommandSender sender) {
        String permission = configService.current().commands().hubPermission();
        return permission.isBlank() || sender.hasPermission(permission);
    }
}
