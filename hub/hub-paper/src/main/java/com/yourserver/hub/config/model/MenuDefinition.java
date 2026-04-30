package com.yourserver.hub.config.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public record MenuDefinition(
        String id,
        String fileName,
        String title,
        int size,
        Optional<MenuFillerDefinition> filler,
        Map<String, MenuItemDefinition> items
) {
    public MenuDefinition {
        filler = filler == null ? Optional.empty() : filler;
        items = Collections.unmodifiableMap(new LinkedHashMap<>(items));
    }
}
