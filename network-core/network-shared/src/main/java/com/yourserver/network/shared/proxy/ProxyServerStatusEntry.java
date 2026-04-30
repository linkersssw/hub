package com.yourserver.network.shared.proxy;

import java.util.Objects;

public record ProxyServerStatusEntry(
        String serverId,
        ProxyServerStatus status,
        int players,
        int maxPlayers,
        String message
) {
    public static final int MAX_MESSAGE_LENGTH = 512;

    public ProxyServerStatusEntry {
        serverId = Objects.requireNonNull(serverId, "serverId").trim();
        if (serverId.isEmpty()) {
            throw new IllegalArgumentException("serverId cannot be empty");
        }
        Objects.requireNonNull(status, "status");
        if (players < 0) {
            throw new IllegalArgumentException("players cannot be negative");
        }
        if (maxPlayers < 0) {
            throw new IllegalArgumentException("maxPlayers cannot be negative");
        }
        if (status != ProxyServerStatus.ONLINE && (players != 0 || maxPlayers != 0)) {
            throw new IllegalArgumentException("offline, unknown and not registered statuses must not carry player counts");
        }
        if (maxPlayers > 0 && players > maxPlayers) {
            throw new IllegalArgumentException("players cannot be greater than maxPlayers");
        }
        message = message == null ? "" : message.trim();
        if (message.length() > MAX_MESSAGE_LENGTH) {
            message = message.substring(0, MAX_MESSAGE_LENGTH);
        }
    }

    public boolean registered() {
        return status != ProxyServerStatus.NOT_REGISTERED;
    }

    public boolean online() {
        return status == ProxyServerStatus.ONLINE;
    }
}
