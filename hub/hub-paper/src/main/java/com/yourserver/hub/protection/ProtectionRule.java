package com.yourserver.hub.protection;

import com.yourserver.hub.config.model.ProtectionSettings;

import java.util.Objects;
import java.util.function.Function;

public enum ProtectionRule {
    BLOCK_BREAK(Category.PLAYER_ACTION, ProtectionSettings::blockBreak, "block-break", true),
    BLOCK_PLACE(Category.PLAYER_ACTION, ProtectionSettings::blockPlace, "block-place", true),
    BLOCK_INTERACT(Category.PLAYER_ACTION, ProtectionSettings::blockInteract, "block-interact", true),
    ITEM_DROP(Category.PLAYER_ACTION, ProtectionSettings::itemDrop, "item-drop", true),
    ITEM_PICKUP(Category.PLAYER_ACTION, ProtectionSettings::itemPickup, "item-pickup", true),
    PVP(Category.PLAYER_ACTION, ProtectionSettings::pvp, "pvp", true),
    DAMAGE(Category.PLAYER_ACTION, ProtectionSettings::damage, "damage", false),
    HUNGER(Category.PLAYER_ACTION, ProtectionSettings::hunger, "hunger", true),
    OFFHAND_SWAP(Category.PLAYER_ACTION, ProtectionSettings::offhandSwap, "offhand-swap", true),
    WEATHER(Category.WORLD_LEVEL, ProtectionSettings::weather, "weather", false),
    MOB_SPAWN(Category.WORLD_LEVEL, ProtectionSettings::mobSpawn, "mob-spawn", false),
    DEATH_MESSAGE(Category.PLAYER_ACTION, ProtectionSettings::deathMessage, "death-message", false);

    public static final String GLOBAL_BYPASS_PERMISSION = "hub.bypass.protection";

    private final Category category;
    private final Function<ProtectionSettings, Boolean> enabledAccessor;
    private final String bypassSuffix;
    private final boolean bypassable;

    ProtectionRule(Category category, Function<ProtectionSettings, Boolean> enabledAccessor, String bypassSuffix,
                   boolean bypassable) {
        this.category = Objects.requireNonNull(category, "category");
        this.enabledAccessor = Objects.requireNonNull(enabledAccessor, "enabledAccessor");
        this.bypassSuffix = Objects.requireNonNull(bypassSuffix, "bypassSuffix");
        this.bypassable = bypassable;
    }

    public Category category() {
        return category;
    }

    public boolean enabled(ProtectionSettings settings) {
        return Boolean.TRUE.equals(enabledAccessor.apply(settings));
    }

    public String bypassPermission() {
        return "hub.bypass." + bypassSuffix;
    }

    public boolean bypassable() {
        return bypassable;
    }

    public enum Category {
        PLAYER_ACTION,
        WORLD_LEVEL
    }
}
