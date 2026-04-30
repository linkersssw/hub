package com.yourserver.hub.hotbar;

import com.yourserver.hub.action.ActionContext;
import com.yourserver.hub.action.ActionService;
import com.yourserver.hub.action.ConsoleCommandHandler;
import com.yourserver.hub.action.MenuActionHandler;
import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.HotbarItemBehavior;
import com.yourserver.hub.config.model.HotbarItemDefinition;
import com.yourserver.hub.config.model.RuntimeConfig;
import com.yourserver.hub.message.MessageService;
import com.yourserver.hub.proxy.ProxyService;
import com.yourserver.hub.scope.WorldScopeService;
import com.yourserver.hub.visibility.VisibilityService;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;
import java.util.Optional;

public final class HotbarService {
    private static final long RESPAWN_RESYNC_DELAY_TICKS = 2L;

    private final JavaPlugin plugin;
    private final ConfigService configService;
    private final MessageService messageService;
    private final ActionService actionService;
    private final ProxyService proxyService;
    private final WorldScopeService worldScopeService;
    private final VisibilityService visibilityService;
    private final HotbarItemStackFactory itemStackFactory;
    private final MenuActionHandler menuActionHandler;
    private final ConsoleCommandHandler consoleCommandHandler;

    public HotbarService(JavaPlugin plugin, ConfigService configService, MessageService messageService,
                         ActionService actionService, ProxyService proxyService, WorldScopeService worldScopeService,
                         VisibilityService visibilityService, MenuActionHandler menuActionHandler,
                         HotbarItemStackFactory itemStackFactory) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.configService = Objects.requireNonNull(configService, "configService");
        this.messageService = Objects.requireNonNull(messageService, "messageService");
        this.actionService = Objects.requireNonNull(actionService, "actionService");
        this.proxyService = Objects.requireNonNull(proxyService, "proxyService");
        this.worldScopeService = Objects.requireNonNull(worldScopeService, "worldScopeService");
        this.visibilityService = Objects.requireNonNull(visibilityService, "visibilityService");
        this.menuActionHandler = Objects.requireNonNull(menuActionHandler, "menuActionHandler");
        this.itemStackFactory = Objects.requireNonNull(itemStackFactory, "itemStackFactory");
        this.consoleCommandHandler = this::dispatchConsoleCommand;
    }

    public HotbarService(JavaPlugin plugin, ConfigService configService, MessageService messageService,
                         ActionService actionService, ProxyService proxyService, WorldScopeService worldScopeService,
                         VisibilityService visibilityService, MenuActionHandler menuActionHandler) {
        this(plugin, configService, messageService, actionService, proxyService, worldScopeService, visibilityService,
                menuActionHandler,
                new HotbarItemStackFactory(
                        new com.yourserver.hub.util.ConfiguredItemStackFactory(messageService),
                        visibilityService
                ));
    }

    public void issue(Player player) {
        Objects.requireNonNull(player, "player");
        runSync(player, this::syncManagedHotbar);
    }

    public void resync(Player player) {
        Objects.requireNonNull(player, "player");
        runSync(player, this::syncManagedHotbar);
    }

    public boolean handleInteract(PlayerInteractEvent event) {
        Objects.requireNonNull(event, "event");

        Player player = event.getPlayer();
        if (!worldScopeService.isLobbyPlayer(player)
                || event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND
                || !isRightClick(event.getAction())) {
            return false;
        }

        ItemStack item = event.getItem();
        Optional<String> managedItemId = getManagedItemId(item);
        if (managedItemId.isEmpty()) {
            return false;
        }

        event.setCancelled(true);
        HotbarItemDefinition definition = findDefinition(managedItemId.get()).orElse(null);
        if (definition == null || !isEligible(player, definition)) {
            resync(player);
            return true;
        }

        if (definition.behavior().isPresent()) {
            HotbarItemBehavior behavior = definition.behavior().get();
            executeBehavior(player, behavior);
            if (!refreshAfterBehavior(player, definition, behavior)) {
                resync(player);
            }
            return true;
        }

        ActionContext context = new ActionContext(
                player,
                messageService,
                proxyService,
                menuActionHandler,
                consoleCommandHandler
        );
        try {
            actionService.executeAll(definition.actions(), context);
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Hotbar actions failed for " + player.getName()
                    + " on item " + definition.id() + ": " + exception.getMessage());
        }
        return true;
    }

    public boolean handleInventoryClick(InventoryClickEvent event) {
        Objects.requireNonNull(event, "event");
        if (!(event.getWhoClicked() instanceof Player player) || !isManagedItemLockEnforced(player)) {
            return false;
        }

        if (!involvesManagedItem(event, player) && !targetsConfiguredManagedSlot(event, player)) {
            return false;
        }

        event.setCancelled(true);
        return true;
    }

    public boolean handleDrop(PlayerDropItemEvent event) {
        Objects.requireNonNull(event, "event");
        if (!isManagedItemLockEnforced(event.getPlayer()) || !isManagedItem(event.getItemDrop().getItemStack())) {
            return false;
        }

        event.setCancelled(true);
        return true;
    }

    public boolean handleInventoryDrag(InventoryDragEvent event) {
        Objects.requireNonNull(event, "event");
        if (!(event.getWhoClicked() instanceof Player player) || !isManagedItemLockEnforced(player)) {
            return false;
        }
        if (isManagedItem(event.getOldCursor())) {
            event.setCancelled(true);
            return true;
        }

        int topSize = event.getView().getTopInventory().getSize();
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot < topSize || rawSlot >= event.getView().countSlots()) {
                continue;
            }
            int convertedSlot = event.getView().convertSlot(rawSlot);
            if (isConfiguredManagedSlotLocked(player, convertedSlot)
                    || isManagedItem(player.getInventory().getItem(convertedSlot))) {
                event.setCancelled(true);
                return true;
            }
        }
        return false;
    }

    public boolean handleSwap(PlayerSwapHandItemsEvent event) {
        Objects.requireNonNull(event, "event");
        if (!isManagedItemLockEnforced(event.getPlayer())) {
            return false;
        }
        if (!isManagedItem(event.getMainHandItem()) && !isManagedItem(event.getOffHandItem())) {
            return false;
        }

        event.setCancelled(true);
        return true;
    }

    public void handleRespawn(PlayerRespawnEvent event) {
        Objects.requireNonNull(event, "event");
        if (!worldScopeService.isLobbyLocation(event.getRespawnLocation())) {
            return;
        }
        plugin.getServer().getScheduler().runTaskLater(plugin,
                () -> resync(event.getPlayer()), RESPAWN_RESYNC_DELAY_TICKS);
    }

    public void handleWorldChange(PlayerChangedWorldEvent event) {
        Objects.requireNonNull(event, "event");
        Player player = event.getPlayer();
        if (worldScopeService.isLobbyPlayer(player)) {
            resync(player);
            return;
        }
        purgeManagedItems(player);
    }

    public boolean isManagedItem(ItemStack item) {
        return getManagedItemId(item).isPresent();
    }

    public Optional<String> getManagedItemId(ItemStack item) {
        if (item == null || item.getType() == Material.AIR || !item.hasItemMeta()) {
            return Optional.empty();
        }

        org.bukkit.persistence.PersistentDataContainer dataContainer = item.getItemMeta().getPersistentDataContainer();
        String owner = dataContainer.get(ManagedItemKeys.ITEM_OWNER, PersistentDataType.STRING);
        if (!ManagedItemKeys.OWNER_VALUE.equals(owner)) {
            return Optional.empty();
        }

        String itemId = dataContainer.get(ManagedItemKeys.ITEM_ID, PersistentDataType.STRING);
        if (itemId == null || itemId.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(itemId);
    }

    private void syncManagedHotbar(Player player) {
        if (!player.isOnline()) {
            return;
        }

        purgeManagedItems(player);
        if (!worldScopeService.isLobbyPlayer(player)) {
            return;
        }

        RuntimeConfig runtimeConfig = configService.current();
        for (HotbarItemDefinition definition : runtimeConfig.hotbar().items().values()) {
            if (!isEligible(player, definition)) {
                continue;
            }
            player.getInventory().setItem(definition.slot(), itemStackFactory.create(player, definition));
        }
    }

    private void purgeManagedItems(Player player) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (isManagedItem(contents[slot])) {
                contents[slot] = null;
            }
        }
        player.getInventory().setContents(contents);
        if (isManagedItem(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
        }
    }

    private boolean isEligible(Player player, HotbarItemDefinition definition) {
        if (definition.permission().isPresent() && !player.hasPermission(definition.permission().get())) {
            return false;
        }
        return definition.behavior()
                .map(this::isBehaviorEnabled)
                .orElse(true);
    }

    private boolean isBehaviorEnabled(HotbarItemBehavior behavior) {
        return switch (behavior) {
            case PLAYER_VISIBILITY_TOGGLE -> configService.current().visibility().enabled();
        };
    }

    private Optional<HotbarItemDefinition> findDefinition(String itemId) {
        return Optional.ofNullable(configService.current().hotbar().items().get(itemId));
    }

    private void executeBehavior(Player player, HotbarItemBehavior behavior) {
        switch (behavior) {
            case PLAYER_VISIBILITY_TOGGLE -> visibilityService.toggle(player);
        }
    }

    private boolean refreshAfterBehavior(Player player, HotbarItemDefinition definition,
                                         HotbarItemBehavior behavior) {
        return switch (behavior) {
            case PLAYER_VISIBILITY_TOGGLE -> refreshManagedHotbarItem(player, definition);
        };
    }

    private boolean refreshManagedHotbarItem(Player player, HotbarItemDefinition definition) {
        if (!player.isOnline()
                || !worldScopeService.isLobbyPlayer(player)
                || !isEligible(player, definition)
                || !isValidInventorySlot(player, definition.slot())) {
            return false;
        }

        ItemStack currentItem = player.getInventory().getItem(definition.slot());
        if (!getManagedItemId(currentItem).filter(definition.id()::equals).isPresent()) {
            return false;
        }

        player.getInventory().setItem(definition.slot(), itemStackFactory.create(player, definition));
        return true;
    }

    private boolean isValidInventorySlot(Player player, int slot) {
        return slot >= 0 && slot < player.getInventory().getSize();
    }

    private boolean involvesManagedItem(InventoryClickEvent event, Player player) {
        if (isManagedItem(event.getCurrentItem()) || isManagedItem(event.getCursor())) {
            return true;
        }
        if (event.getClick() == ClickType.NUMBER_KEY) {
            int hotbarButton = event.getHotbarButton();
            if (hotbarButton >= 0) {
                return isManagedItem(player.getInventory().getItem(hotbarButton));
            }
        }
        return false;
    }

    private boolean targetsConfiguredManagedSlot(InventoryClickEvent event, Player player) {
        int rawSlot = event.getRawSlot();
        int topSize = event.getView().getTopInventory().getSize();
        if (rawSlot < topSize || rawSlot >= event.getView().countSlots()) {
            return false;
        }
        return isConfiguredManagedSlotLocked(player, event.getView().convertSlot(rawSlot));
    }

    private boolean isManagedItemLockEnforced(Player player) {
        return worldScopeService.isLobbyPlayer(player) && configService.current().hotbar().lockManagedItems();
    }

    private boolean isConfiguredManagedSlotLocked(Player player, int slot) {
        return isManagedItemLockEnforced(player) && isConfiguredManagedSlot(slot);
    }

    private boolean isConfiguredManagedSlot(int slot) {
        for (HotbarItemDefinition definition : configService.current().hotbar().items().values()) {
            if (definition.slot() == slot) {
                return true;
            }
        }
        return false;
    }

    private boolean isRightClick(Action action) {
        return action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
    }

    private void dispatchConsoleCommand(String command) {
        if (command.isBlank()) {
            return;
        }
        plugin.getServer().dispatchCommand(plugin.getServer().getConsoleSender(), command);
    }

    private void runSync(Player player, java.util.function.Consumer<Player> operation) {
        if (!Bukkit.isPrimaryThread()) {
            plugin.getServer().getScheduler().runTask(plugin, () -> operation.accept(player));
            return;
        }
        operation.accept(player);
    }
}
