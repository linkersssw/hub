package com.yourserver.hub.config.model;

import com.yourserver.hub.visibility.VisibilityMode;

public record VisibilitySettings(
        boolean enabled,
        VisibilityMode defaultMode,
        int toggleCooldownMs
) {
}
