package com.yourserver.network.shared.proxy;

import java.util.Objects;
import java.util.UUID;

public record ProxyConnectRequest(
        UUID requestId,
        UUID playerId,
        String targetServer
) {
    public ProxyConnectRequest {
        Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(playerId, "playerId");
        targetServer = Objects.requireNonNull(targetServer, "targetServer").trim();
    }
}
