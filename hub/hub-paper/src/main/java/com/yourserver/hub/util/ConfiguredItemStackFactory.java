package com.yourserver.hub.util;

import com.yourserver.hub.config.model.ItemDefinition;
import com.yourserver.hub.message.MessageService;
import net.kyori.adventure.text.Component;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ConfiguredItemStackFactory {
    private final MessageService messageService;

    public ConfiguredItemStackFactory(MessageService messageService) {
        this.messageService = Objects.requireNonNull(messageService, "messageService");
    }

    public ItemStack create(Player player, ItemDefinition definition) {
        return create(player, definition, Map.of());
    }

    public ItemStack create(Player player, ItemDefinition definition, Map<String, String> placeholders) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(definition, "definition");
        Objects.requireNonNull(placeholders, "placeholders");

        ItemStack itemStack = new ItemStack(definition.material(), definition.amount());
        ItemMeta itemMeta = itemStack.getItemMeta();
        if (itemMeta == null) {
            return itemStack;
        }

        if (!definition.name().isEmpty()) {
            itemMeta.displayName(messageService.renderConfigured(player, definition.name(), placeholders));
        }
        if (!definition.lore().isEmpty()) {
            List<Component> lore = new ArrayList<>(definition.lore().size());
            for (String line : definition.lore()) {
                lore.add(messageService.renderConfigured(player, line, placeholders));
            }
            itemMeta.lore(lore);
        }

        definition.customModelData().ifPresent(modelData -> applyCustomModelData(itemMeta, modelData));
        for (String flagName : definition.itemFlags()) {
            itemMeta.addItemFlags(ItemFlag.valueOf(flagName));
        }
        if (definition.glow()) {
            itemMeta.addEnchant(Enchantment.UNBREAKING, 1, true);
            itemMeta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }

        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private void applyCustomModelData(ItemMeta itemMeta, int modelData) {
        CustomModelDataComponent component = itemMeta.getCustomModelDataComponent();
        component.setFloats(List.of((float) modelData));
        itemMeta.setCustomModelDataComponent(component);
    }
}
