package com.yourserver.hub.menu;

import com.yourserver.hub.config.model.MenuDefinition;
import com.yourserver.hub.config.model.MenuFillerDefinition;
import com.yourserver.hub.config.model.MenuItemDefinition;
import com.yourserver.hub.message.MessageService;
import com.yourserver.hub.util.ConfiguredItemStackFactory;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class MenuRenderer {
    private final MessageService messageService;
    private final ConfiguredItemStackFactory itemStackFactory;
    private final ServerStatusPlaceholderResolver serverStatusPlaceholderResolver;

    public MenuRenderer(MessageService messageService, ServerStatusPlaceholderResolver serverStatusPlaceholderResolver) {
        this(messageService, new ConfiguredItemStackFactory(messageService), serverStatusPlaceholderResolver);
    }

    MenuRenderer(MessageService messageService, ConfiguredItemStackFactory itemStackFactory,
                 ServerStatusPlaceholderResolver serverStatusPlaceholderResolver) {
        this.messageService = Objects.requireNonNull(messageService, "messageService");
        this.itemStackFactory = Objects.requireNonNull(itemStackFactory, "itemStackFactory");
        this.serverStatusPlaceholderResolver = Objects.requireNonNull(serverStatusPlaceholderResolver,
                "serverStatusPlaceholderResolver");
    }

    public Inventory render(Player player, MenuDefinition menuDefinition) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(menuDefinition, "menuDefinition");
        requirePrimaryThread();

        Map<Integer, MenuItemDefinition> visibleItemsBySlot = visibleItems(player, menuDefinition);
        Set<Integer> reservedSlots = new LinkedHashSet<>();
        for (MenuItemDefinition item : menuDefinition.items().values()) {
            reservedSlots.add(item.slot());
        }

        RenderedMenuHolder holder = new RenderedMenuHolder(menuDefinition.id(), visibleItemsBySlot);
        Inventory inventory = Bukkit.createInventory(holder, menuDefinition.size(),
                messageService.renderConfigured(player, menuDefinition.title()));
        holder.bind(inventory);

        applyFiller(inventory, player, menuDefinition, reservedSlots);
        for (Map.Entry<Integer, MenuItemDefinition> entry : visibleItemsBySlot.entrySet()) {
            inventory.setItem(entry.getKey(), itemStackFactory.create(player, entry.getValue().item(),
                    serverStatusPlaceholderResolver.placeholders(entry.getValue())));
        }
        return inventory;
    }

    private Map<Integer, MenuItemDefinition> visibleItems(Player player, MenuDefinition menuDefinition) {
        Map<Integer, MenuItemDefinition> visibleItems = new LinkedHashMap<>();
        for (MenuItemDefinition item : menuDefinition.items().values()) {
            if (item.permission().isPresent() && !player.hasPermission(item.permission().get())) {
                continue;
            }
            visibleItems.put(item.slot(), item);
        }
        return visibleItems;
    }

    private void applyFiller(Inventory inventory, Player player, MenuDefinition menuDefinition, Set<Integer> reservedSlots) {
        menuDefinition.filler()
                .filter(MenuFillerDefinition::enabled)
                .ifPresent(filler -> {
                    ItemStack template = itemStackFactory.create(player, filler.item());
                    for (int slot = 0; slot < inventory.getSize(); slot++) {
                        if (reservedSlots.contains(slot)) {
                            continue;
                        }
                        inventory.setItem(slot, template.clone());
                    }
                });
    }

    private void requirePrimaryThread() {
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("MenuRenderer must only run on the primary server thread");
        }
    }
}
