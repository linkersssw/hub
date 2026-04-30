package com.yourserver.hub.config.model;

import org.bukkit.Material;

import java.util.List;
import java.util.Optional;

public record ItemDefinition(
        Material material,
        int amount,
        String name,
        List<String> lore,
        Optional<Integer> customModelData,
        boolean glow,
        List<String> itemFlags
) {
    public ItemDefinition {
        lore = List.copyOf(lore);
        customModelData = customModelData == null ? Optional.empty() : customModelData;
        itemFlags = List.copyOf(itemFlags);
    }
}
