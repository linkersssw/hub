package com.yourserver.hub.hotbar;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;

import java.util.Objects;

public final class HotbarListener implements Listener {
    private final HotbarService hotbarService;

    public HotbarListener(HotbarService hotbarService) {
        this.hotbarService = Objects.requireNonNull(hotbarService, "hotbarService");
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        hotbarService.handleInteract(event);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        hotbarService.handleInventoryClick(event);
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        hotbarService.handleInventoryDrag(event);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        hotbarService.handleDrop(event);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        hotbarService.handleSwap(event);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        hotbarService.handleRespawn(event);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        hotbarService.handleWorldChange(event);
    }
}
