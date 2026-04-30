package com.yourserver.hub.config.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public record SpawnData(Optional<SpawnLocation> global, Map<String, SpawnLocation> worldSpawns) {
    public SpawnData {
        global = global == null ? Optional.empty() : global;
        worldSpawns = worldSpawns == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(worldSpawns));
    }

    public SpawnData(Optional<SpawnLocation> global) {
        this(global, Map.of());
    }

    public Optional<SpawnLocation> location() {
        return global;
    }

    public boolean isSet() {
        return global.isPresent();
    }
}
