package com.yourserver.hub.command;

import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.ServerRole;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.message.MessageService;
import com.yourserver.hub.scope.WorldScopeService;
import com.yourserver.hub.spawn.SpawnService;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class SetHubCommand implements CommandExecutor {
    private final JavaPlugin plugin;
    private final ConfigService configService;
    private final MessageService messageService;
    private final WorldScopeService worldScopeService;
    private final SpawnService spawnService;

    public SetHubCommand(JavaPlugin plugin, ConfigService configService, MessageService messageService,
                         WorldScopeService worldScopeService, SpawnService spawnService) {
        this.plugin = plugin;
        this.configService = configService;
        this.messageService = messageService;
        this.worldScopeService = worldScopeService;
        this.spawnService = spawnService;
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
        if (!worldScopeService.isLobbyPlayer(player)) {
            messageService.send(player, MessageKey.SPAWN_OUT_OF_SCOPE);
            return true;
        }

        try {
            if (args.length > 0 && "global".equalsIgnoreCase(args[0])) {
                spawnService.setSpawn(player.getLocation());
            } else if (args.length == 2 && "world".equalsIgnoreCase(args[0])) {
                spawnService.setSpawn(args[1], player.getLocation());
            } else if (configService.current().server().role() == ServerRole.MAIN_HUB) {
                spawnService.setSpawn(player.getLocation());
            } else {
                spawnService.setSpawn(player.getWorld().getName(), player.getLocation());
            }
            messageService.send(player, MessageKey.SPAWN_SET);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            plugin.getLogger().warning("Could not set hub spawn: " + exception.getMessage());
            messageService.send(player, MessageKey.SPAWN_SAVE_FAILED);
        }
        return true;
    }

    private boolean hasAccess(CommandSender sender) {
        String permission = configService.current().commands().setHubPermission();
        return permission.isBlank() || sender.hasPermission(permission);
    }
}
