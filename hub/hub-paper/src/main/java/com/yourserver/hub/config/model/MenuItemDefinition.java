package com.yourserver.hub.config.model;

import com.yourserver.hub.action.Action;

import java.util.List;
import java.util.Optional;

public record MenuItemDefinition(
        String id,
        int slot,
        Optional<String> permission,
        ItemDefinition item,
        List<Action> actions
) {
    public MenuItemDefinition {
        permission = permission == null ? Optional.empty() : permission;
        actions = List.copyOf(actions);
    }
}
