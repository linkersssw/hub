package com.yourserver.hub.config.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record MenuDiscovery(Map<String, MenuDefinition> menus) {
    public MenuDiscovery {
        menus = Collections.unmodifiableMap(new LinkedHashMap<>(menus));
    }

    public int count() {
        return menus.size();
    }
}
