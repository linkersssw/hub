package com.yourserver.hub.join;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.Objects;

public final class JoinListener implements Listener {
    private final JoinService joinService;

    public JoinListener(JoinService joinService) {
        this.joinService = Objects.requireNonNull(joinService, "joinService");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        joinService.handleJoin(event.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        joinService.handleRespawn(event.getPlayer(), event.getRespawnLocation());
    }
}
