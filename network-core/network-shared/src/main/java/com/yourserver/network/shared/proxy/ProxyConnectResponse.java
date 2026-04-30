package com.yourserver.network.shared.proxy;

import java.util.Objects;
import java.util.UUID;

public record ProxyConnectResponse(
        UUID requestId,
        ProxyConnectStatus status,
        String message
) {
    public ProxyConnectResponse {
        Objects.requireNonNull(requestId, "requestId");
        Objects.requireNonNull(status, "status");
        message = message == null ? "" : message;
    }
}
