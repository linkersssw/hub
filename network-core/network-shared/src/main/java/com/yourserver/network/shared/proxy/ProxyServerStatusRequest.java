package com.yourserver.network.shared.proxy;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public record ProxyServerStatusRequest(
        UUID requestId,
        List<String> serverIds
) {
    public static final int MAX_SERVER_IDS = 128;

    public ProxyServerStatusRequest {
        Objects.requireNonNull(requestId, "requestId");
        serverIds = normalizeServerIds(serverIds);
    }

    private static List<String> normalizeServerIds(List<String> rawServerIds) {
        Objects.requireNonNull(rawServerIds, "serverIds");
        Set<String> normalized = new LinkedHashSet<>();
        for (String rawServerId : rawServerIds) {
            String serverId = Objects.requireNonNull(rawServerId, "serverId").trim();
            if (serverId.isEmpty()) {
                throw new IllegalArgumentException("serverId cannot be empty");
            }
            normalized.add(serverId);
        }
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("serverIds cannot be empty");
        }
        if (normalized.size() > MAX_SERVER_IDS) {
            throw new IllegalArgumentException("too many serverIds: " + normalized.size());
        }
        return List.copyOf(new ArrayList<>(normalized));
    }
}
