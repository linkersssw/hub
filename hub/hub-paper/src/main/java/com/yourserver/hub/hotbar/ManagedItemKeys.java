package com.yourserver.hub.hotbar;

import org.bukkit.NamespacedKey;

public final class ManagedItemKeys {
    public static final NamespacedKey ITEM_ID = new NamespacedKey("hub", "item_id");
    public static final NamespacedKey ITEM_OWNER = new NamespacedKey("hub", "managed_item_owner");
    public static final String OWNER_VALUE = "hub-paper";

    private ManagedItemKeys() {
    }
}
