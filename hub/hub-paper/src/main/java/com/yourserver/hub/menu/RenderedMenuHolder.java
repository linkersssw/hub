package com.yourserver.hub.menu;

import com.yourserver.hub.config.model.MenuItemDefinition;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class RenderedMenuHolder implements InventoryHolder {
    private final String menuId;
    private final Map<Integer, MenuItemDefinition> itemsBySlot;
    private Inventory inventory;

    public RenderedMenuHolder(String menuId, Map<Integer, MenuItemDefinition> itemsBySlot) {
        this.menuId = Objects.requireNonNull(menuId, "menuId");
        this.itemsBySlot = Collections.unmodifiableMap(new LinkedHashMap<>(itemsBySlot));
    }

    public String menuId() {
        return menuId;
    }

    public Optional<MenuItemDefinition> itemAt(int slot) {
        return Optional.ofNullable(itemsBySlot.get(slot));
    }

    void bind(Inventory inventory) {
        this.inventory = Objects.requireNonNull(inventory, "inventory");
    }

    @Override
    public Inventory getInventory() {
        if (inventory == null) {
            throw new IllegalStateException("Rendered menu inventory has not been bound yet");
        }
        return inventory;
    }
}
