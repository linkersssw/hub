package com.yourserver.hub.lobby.provisioning;

import java.util.Objects;

public record SpawnChunkPreloadResult(
        String worldName,
        SpawnChunkPreloadStatus status,
        int radius,
        int requestedChunks,
        int loadedChunks,
        String message
) {
    public SpawnChunkPreloadResult {
        worldName = worldName == null || worldName.isBlank() ? "<unknown>" : worldName;
        status = Objects.requireNonNull(status, "status");
        message = message == null ? "" : message;
    }
}
