package com.yourserver.hub.proxy;

import com.yourserver.network.shared.proxy.ProxyServerStatus;

public record ServerStatusDiagnosticsEntry(
        String serverId,
        ProxyServerStatus status,
        int players,
        int maxPlayers,
        String message,
        long updatedAtMillis,
        boolean stale
) {
}
