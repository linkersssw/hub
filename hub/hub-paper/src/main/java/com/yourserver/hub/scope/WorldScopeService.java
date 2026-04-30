package com.yourserver.hub.scope;

import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.WorldSettings;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.Objects;

public final class WorldScopeService {
    private final ConfigService configService;

    public WorldScopeService(ConfigService configService) {
        this.configService = Objects.requireNonNull(configService, "configService");
    }

    public boolean isLobbyWorld(World world) {
        if (world == null) {
            return false;
        }

        WorldSettings settings = configService.current().worlds();
        String worldName = world.getName().toLowerCase(Locale.ROOT);
        return switch (settings.mode()) {
            case ALL -> true;
            case WHITELIST -> settings.names().contains(worldName);
            case BLACKLIST -> !settings.names().contains(worldName);
        };
    }

    public boolean isLobbyLocation(Location location) {
        return location != null && isLobbyWorld(location.getWorld());
    }

    public boolean isLobbyPlayer(Player player) {
        return player != null && isLobbyWorld(player.getWorld());
    }
}
