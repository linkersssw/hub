package com.yourserver.network.shared.proxy;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record ProxyServerStatusResponse(
        UUID requestId,
        List<ProxyServerStatusEntry> servers
) {
    public ProxyServerStatusResponse {
        Objects.requireNonNull(requestId, "requestId");
        servers = List.copyOf(Objects.requireNonNull(servers, "servers"));
    }
}
