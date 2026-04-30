package com.yourserver.hub.config.model;

import com.yourserver.hub.action.Action;
import org.bukkit.GameMode;

import java.util.List;

public record JoinSettings(
        boolean heal,
        boolean feed,
        boolean extinguish,
        boolean clearInventory,
        JoinCleanupSettings cleanup,
        GameMode gameMode,
        List<Action> actions
) {
    public JoinSettings {
        actions = List.copyOf(actions);
    }
}
