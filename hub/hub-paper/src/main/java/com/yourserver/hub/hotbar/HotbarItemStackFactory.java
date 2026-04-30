package com.yourserver.hub.hotbar;

import com.yourserver.hub.config.model.HotbarItemBehavior;
import com.yourserver.hub.config.model.HotbarItemDefinition;
import com.yourserver.hub.config.model.ItemDefinition;
import com.yourserver.hub.util.ConfiguredItemStackFactory;
import com.yourserver.hub.visibility.VisibilityMode;
import com.yourserver.hub.visibility.VisibilityService;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.Objects;

final class HotbarItemStackFactory {
    private final ConfiguredItemStackFactory configuredItemStackFactory;
    private final VisibilityService visibilityService;

    HotbarItemStackFactory(ConfiguredItemStackFactory configuredItemStackFactory, VisibilityService visibilityService) {
        this.configuredItemStackFactory = Objects.requireNonNull(configuredItemStackFactory, "configuredItemStackFactory");
        this.visibilityService = Objects.requireNonNull(visibilityService, "visibilityService");
    }

    ItemStack create(Player player, HotbarItemDefinition definition) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(definition, "definition");

        ItemDefinition itemDefinition = resolveItemDefinition(player, definition);
        ItemStack itemStack = configuredItemStackFactory.create(player, itemDefinition);
        ItemMeta itemMeta = itemStack.getItemMeta();
        if (itemMeta == null) {
            return itemStack;
        }

        itemMeta.getPersistentDataContainer().set(ManagedItemKeys.ITEM_OWNER, PersistentDataType.STRING,
                ManagedItemKeys.OWNER_VALUE);
        itemMeta.getPersistentDataContainer().set(ManagedItemKeys.ITEM_ID, PersistentDataType.STRING, definition.id());
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private ItemDefinition resolveItemDefinition(Player player, HotbarItemDefinition definition) {
        if (definition.behavior().orElse(null) == HotbarItemBehavior.PLAYER_VISIBILITY_TOGGLE) {
            VisibilityMode visibilityMode = visibilityService.getMode(player);
            ItemDefinition stateItem = definition.stateItems().get(visibilityMode);
            if (stateItem != null) {
                return stateItem;
            }
        }
        return definition.item().orElseThrow(() ->
                new IllegalStateException("Hotbar item is missing renderable item definition: " + definition.id()));
    }
}
