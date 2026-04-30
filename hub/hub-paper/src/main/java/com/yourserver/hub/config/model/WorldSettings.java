package com.yourserver.hub.config.model;

import com.yourserver.hub.scope.WorldScopeMode;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public record WorldSettings(
        WorldScopeMode mode,
        Set<String> names
) {
    public WorldSettings {
        names = Collections.unmodifiableSet(new LinkedHashSet<>(names));
    }
}
