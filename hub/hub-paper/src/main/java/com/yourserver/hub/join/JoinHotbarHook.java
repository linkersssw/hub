package com.yourserver.hub.join;

import org.bukkit.entity.Player;

@FunctionalInterface
public interface JoinHotbarHook {
    void issue(Player player);

    static JoinHotbarHook noop() {
        return player -> {
        };
    }
}
