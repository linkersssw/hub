package com.yourserver.hub.lobby;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

final class BukkitLobbyWorldResolver implements LobbyWorldResolver {
    private final JavaPlugin plugin;

    BukkitLobbyWorldResolver(JavaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    @Override
    public World world(String name) {
        return Bukkit.getWorld(name);
    }

    @Override
    public boolean worldFolderExists(String name) {
        return worldPath(name)
                .filter(path -> Files.isDirectory(path) && Files.isRegularFile(path.resolve("level.dat")))
                .isPresent();
    }

    @Override
    public World loadWorld(String name) {
        World loaded = world(name);
        if (loaded != null) {
            return loaded;
        }
        if (!worldFolderExists(name)) {
            return null;
        }
        return new WorldCreator(name).createWorld();
    }

    @Override
    public int playerCount(World world) {
        return world.getPlayers().size();
    }

    private java.util.Optional<Path> worldPath(String name) {
        if (name == null || name.isBlank()) {
            return java.util.Optional.empty();
        }
        Path container = plugin.getServer().getWorldContainer().toPath().toAbsolutePath().normalize();
        Path worldPath = container.resolve(name).normalize();
        if (!worldPath.startsWith(container)) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(worldPath);
    }
}
