package com.yourserver.hub.config.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record HotbarSettings(
        boolean lockManagedItems,
        Map<String, HotbarItemDefinition> items
) {
    public HotbarSettings {
        items = Collections.unmodifiableMap(new LinkedHashMap<>(items));
    }
}
