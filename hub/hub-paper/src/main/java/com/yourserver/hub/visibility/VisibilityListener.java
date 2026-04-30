package com.yourserver.hub.visibility;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Objects;

public final class VisibilityListener implements Listener {
    private final VisibilityService visibilityService;

    public VisibilityListener(VisibilityService visibilityService) {
        this.visibilityService = Objects.requireNonNull(visibilityService, "visibilityService");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        visibilityService.handleJoin(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        visibilityService.handleQuit(event.getPlayer());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        visibilityService.handleWorldChange(event.getPlayer());
    }
}
