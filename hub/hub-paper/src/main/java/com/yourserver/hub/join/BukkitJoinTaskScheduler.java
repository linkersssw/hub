package com.yourserver.hub.join;

import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;

final class BukkitJoinTaskScheduler implements JoinTaskScheduler {
    private final JavaPlugin plugin;

    BukkitJoinTaskScheduler(JavaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    @Override
    public void runTask(Runnable task) {
        plugin.getServer().getScheduler().runTask(plugin, task);
    }

    @Override
    public void runTaskLater(Runnable task, long delayTicks) {
        plugin.getServer().getScheduler().runTaskLater(plugin, task, delayTicks);
    }
}
