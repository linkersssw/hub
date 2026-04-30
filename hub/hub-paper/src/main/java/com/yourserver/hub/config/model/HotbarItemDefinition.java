package com.yourserver.hub.config.model;

import com.yourserver.hub.action.Action;
import com.yourserver.hub.visibility.VisibilityMode;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public record HotbarItemDefinition(
        String id,
        int slot,
        Optional<String> permission,
        Optional<HotbarItemBehavior> behavior,
        Optional<ItemDefinition> item,
        Map<VisibilityMode, ItemDefinition> stateItems,
        List<Action> actions
) {
    public HotbarItemDefinition {
        permission = permission == null ? Optional.empty() : permission;
        behavior = behavior == null ? Optional.empty() : behavior;
        item = item == null ? Optional.empty() : item;
        stateItems = Collections.unmodifiableMap(new LinkedHashMap<>(stateItems));
        actions = List.copyOf(actions);
    }
}
