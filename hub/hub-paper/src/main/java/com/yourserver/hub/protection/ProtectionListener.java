package com.yourserver.hub.protection;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.GameMode;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.Objects;

public final class ProtectionListener implements Listener {
    private final ProtectionService protectionService;

    public ProtectionListener(ProtectionService protectionService) {
        this.protectionService = Objects.requireNonNull(protectionService, "protectionService");
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!protectionService.shouldCancel(event.getPlayer(), ProtectionRule.BLOCK_BREAK)) {
            return;
        }
        event.setCancelled(true);
        if (event.getPlayer().getGameMode() == GameMode.ADVENTURE) {
            return;
        }
        protectionService.handleViolation(event.getPlayer(), ProtectionRule.BLOCK_BREAK);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!protectionService.shouldCancel(event.getPlayer(), ProtectionRule.BLOCK_PLACE)) {
            return;
        }
        event.setCancelled(true);
        protectionService.handleViolation(event.getPlayer(), ProtectionRule.BLOCK_PLACE);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (!protectionService.shouldCancelBlockInteract(event.getPlayer(), event.getAction(), event.getItem())) {
            return;
        }
        event.setCancelled(true);
        if (event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.getAction() == org.bukkit.event.block.Action.LEFT_CLICK_BLOCK
                && event.getPlayer().getGameMode() == GameMode.ADVENTURE) {
            return;
        }
        protectionService.handleViolation(event.getPlayer(), ProtectionRule.BLOCK_INTERACT);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (!protectionService.shouldCancel(event.getPlayer(), ProtectionRule.ITEM_DROP)) {
            return;
        }
        event.setCancelled(true);
        protectionService.handleViolation(event.getPlayer(), ProtectionRule.ITEM_DROP);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)
                || !protectionService.shouldCancel(player, ProtectionRule.ITEM_PICKUP)) {
            return;
        }
        event.setCancelled(true);
        protectionService.handleViolation(player, ProtectionRule.ITEM_PICKUP);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }

        Player attacker = attackingPlayer(event.getDamager());
        if (attacker == null || !protectionService.shouldCancel(attacker, ProtectionRule.PVP)) {
            return;
        }

        event.setCancelled(true);
        protectionService.handleViolation(attacker, ProtectionRule.PVP);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
            if (protectionService.handleVoidRescue(player)) {
                event.setCancelled(true);
            }
            return;
        }
        if (event instanceof EntityDamageByEntityEvent damageByEntity
                && attackingPlayer(damageByEntity.getDamager()) != null) {
            return;
        }
        if (!protectionService.shouldCancel(player, ProtectionRule.DAMAGE)) {
            return;
        }

        event.setCancelled(true);
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            return;
        }
        protectionService.handleViolation(player, ProtectionRule.DAMAGE);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFoodLevelChange(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player)
                || !protectionService.shouldCancel(player, ProtectionRule.HUNGER)) {
            return;
        }
        event.setCancelled(true);
        protectionService.handleViolation(player, ProtectionRule.HUNGER);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (!protectionService.shouldCancel(event.getPlayer(), ProtectionRule.OFFHAND_SWAP)) {
            return;
        }
        event.setCancelled(true);
        protectionService.handleViolation(event.getPlayer(), ProtectionRule.OFFHAND_SWAP);
    }

    @EventHandler(ignoreCancelled = true)
    public void onWeatherChange(WeatherChangeEvent event) {
        if (!event.toWeatherState()
                || !protectionService.shouldCancel(event.getWorld(), ProtectionRule.WEATHER)) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        if (!protectionService.shouldCancel(event.getLocation(), ProtectionRule.MOB_SPAWN)) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (!protectionService.shouldCancel(event.getLocation(), ProtectionRule.BLOCK_BREAK)) {
            return;
        }
        event.blockList().clear();
        event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (!protectionService.shouldCancel(event.getBlock().getLocation(), ProtectionRule.BLOCK_BREAK)) {
            return;
        }
        event.blockList().clear();
        event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        if (!protectionService.shouldCancel(event.getBlock().getLocation(), ProtectionRule.BLOCK_BREAK)) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockIgnite(BlockIgniteEvent event) {
        if (!protectionService.shouldCancel(event.getBlock().getLocation(), ProtectionRule.BLOCK_PLACE)) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        if (!protectionService.shouldCancel(event.getBlock().getLocation(), ProtectionRule.BLOCK_BREAK)) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        protectionService.applyRuntimeWorldProtection();
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        if (!protectionService.shouldCancel(event.getEntity(), ProtectionRule.DEATH_MESSAGE)) {
            return;
        }
        event.deathMessage(null);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        protectionService.clearState(event.getPlayer());
    }

    private Player attackingPlayer(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player player) {
            return player;
        }
        return null;
    }
}
