package com.yourserver.hub.menu;

import com.yourserver.hub.action.ActionContext;
import com.yourserver.hub.action.ActionService;
import com.yourserver.hub.action.ConsoleCommandHandler;
import com.yourserver.hub.action.MenuActionHandler;
import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.MenuDefinition;
import com.yourserver.hub.config.model.MenuItemDefinition;
import com.yourserver.hub.message.MessageKey;
import com.yourserver.hub.message.MessagePlaceholders;
import com.yourserver.hub.message.MessageService;
import com.yourserver.hub.proxy.ProxyService;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class MenuService implements MenuActionHandler {
    private final JavaPlugin plugin;
    private final ConfigService configService;
    private final MessageService messageService;
    private final ActionService actionService;
    private final ProxyService proxyService;
    private final MenuRenderer menuRenderer;
    private final ConsoleCommandHandler consoleCommandHandler;

    public MenuService(JavaPlugin plugin, ConfigService configService, MessageService messageService,
                       ActionService actionService, ProxyService proxyService, MenuRenderer menuRenderer) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.configService = Objects.requireNonNull(configService, "configService");
        this.messageService = Objects.requireNonNull(messageService, "messageService");
        this.actionService = Objects.requireNonNull(actionService, "actionService");
        this.proxyService = Objects.requireNonNull(proxyService, "proxyService");
        this.menuRenderer = Objects.requireNonNull(menuRenderer, "menuRenderer");
        this.consoleCommandHandler = this::dispatchConsoleCommand;
    }

    @Override
    public void open(Player player, String menuId) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(menuId, "menuId");

        if (!Bukkit.isPrimaryThread()) {
            plugin.getServer().getScheduler().runTask(plugin, () -> openSync(player, menuId));
            return;
        }
        openSync(player, menuId);
    }

    public void close(Player player) {
        Objects.requireNonNull(player, "player");

        if (!Bukkit.isPrimaryThread()) {
            plugin.getServer().getScheduler().runTask(plugin, () -> closeSync(player));
            return;
        }
        closeSync(player);
    }

    public boolean closeIfOpen(Player player) {
        Objects.requireNonNull(player, "player");

        if (!player.isOnline()) {
            return false;
        }
        if (renderedMenuHolder(player.getOpenInventory().getTopInventory()) == null) {
            return false;
        }
        player.closeInventory();
        return true;
    }

    public Optional<MenuDefinition> find(String menuId) {
        Objects.requireNonNull(menuId, "menuId");
        return Optional.ofNullable(configService.current().menus().menus().get(menuId));
    }

    public boolean handleClick(InventoryClickEvent event) {
        Objects.requireNonNull(event, "event");

        RenderedMenuHolder holder = renderedMenuHolder(event.getView().getTopInventory());
        if (holder == null) {
            return false;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            return true;
        }
        if (event.getClickedInventory() == null) {
            return false;
        }

        int topSize = event.getView().getTopInventory().getSize();
        if (event.getRawSlot() < topSize) {
            event.setCancelled(true);
            executeItemActions(player, holder, event.getRawSlot());
            return true;
        }

        if (event.isShiftClick()
                || event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY
                || event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            event.setCancelled(true);
            return true;
        }
        return false;
    }

    public boolean handleDrag(InventoryDragEvent event) {
        Objects.requireNonNull(event, "event");

        RenderedMenuHolder holder = renderedMenuHolder(event.getView().getTopInventory());
        if (holder == null) {
            return false;
        }

        int topSize = event.getView().getTopInventory().getSize();
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot < topSize) {
                event.setCancelled(true);
                return true;
            }
        }
        return false;
    }

    private void openSync(Player player, String menuId) {
        if (!player.isOnline()) {
            return;
        }

        String requestedMenuId = menuId.trim();
        Optional<MenuDefinition> menuDefinition = find(requestedMenuId);
        if (menuDefinition.isEmpty()) {
            messageService.send(player, MessageKey.MENU_UNKNOWN,
                    Map.of(MessagePlaceholders.MENU, requestedMenuId));
            plugin.getLogger().warning("Attempted to open unknown menu id: " + requestedMenuId);
            return;
        }

        player.openInventory(menuRenderer.render(player, menuDefinition.get()));
    }

    private void closeSync(Player player) {
        closeIfOpen(player);
    }

    private void executeItemActions(Player player, RenderedMenuHolder holder, int rawSlot) {
        Optional<MenuItemDefinition> itemDefinition = holder.itemAt(rawSlot);
        if (itemDefinition.isEmpty()) {
            return;
        }

        ActionContext context = new ActionContext(
                player,
                messageService,
                proxyService,
                this,
                consoleCommandHandler
        );
        try {
            actionService.executeAll(itemDefinition.get().actions(), context);
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Menu actions failed for " + player.getName()
                    + " in menu " + holder.menuId()
                    + " at slot " + rawSlot + ": " + exception.getMessage());
        }
    }

    private void dispatchConsoleCommand(String command) {
        if (command.isBlank()) {
            return;
        }
        plugin.getServer().dispatchCommand(plugin.getServer().getConsoleSender(), command);
    }

    private RenderedMenuHolder renderedMenuHolder(Inventory inventory) {
        InventoryHolder holder = inventory.getHolder();
        if (holder instanceof RenderedMenuHolder renderedMenuHolder) {
            return renderedMenuHolder;
        }
        return null;
    }
}
