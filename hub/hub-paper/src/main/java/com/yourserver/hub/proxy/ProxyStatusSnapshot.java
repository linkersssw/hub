package com.yourserver.hub.proxy;

public record ProxyStatusSnapshot(
        String configuredMode,
        String activeAdapter,
        String channel,
        boolean fallbackEnabled,
        ProxyTransportState transportState,
        int pendingRequests
) {
}
