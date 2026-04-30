package com.yourserver.hub.config.model;

import java.time.Instant;

public record ConfigMetadata(
        int schemaVersion,
        Instant loadedAt
) {
}
