package com.yourserver.hub.proxy;

import java.util.List;

public record ServerStatusDiagnosticsSnapshot(
        boolean enabled,
        String channel,
        int updateIntervalSeconds,
        int requestTimeoutMs,
        int staleAfterSeconds,
        long lastSuccessfulUpdateAtMillis,
        List<String> configuredServerIds,
        List<ServerStatusDiagnosticsEntry> serverStatuses,
        int pendingRequests,
        long lastDecodeErrorAtMillis,
        String lastDecodeError,
        long lastTimeoutAtMillis,
        String lastTimeout
) {
    public ServerStatusDiagnosticsSnapshot {
        configuredServerIds = List.copyOf(configuredServerIds);
        serverStatuses = List.copyOf(serverStatuses);
        lastDecodeError = lastDecodeError == null ? "" : lastDecodeError;
        lastTimeout = lastTimeout == null ? "" : lastTimeout;
    }
}
