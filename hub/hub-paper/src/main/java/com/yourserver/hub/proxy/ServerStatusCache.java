package com.yourserver.hub.proxy;

import com.yourserver.network.shared.proxy.ProxyServerStatus;
import com.yourserver.network.shared.proxy.ProxyServerStatusEntry;

import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class ServerStatusCache {
    private final Map<String, CachedServerStatus> statuses = new LinkedHashMap<>();

    public void update(Collection<ProxyServerStatusEntry> entries) {
        Objects.requireNonNull(entries, "entries");
        long updatedAtMillis = now();
        for (ProxyServerStatusEntry entry : entries) {
            statuses.put(entry.serverId(), new CachedServerStatus(entry, updatedAtMillis));
        }
    }

    public void markUnknown(Collection<String> serverIds) {
        Objects.requireNonNull(serverIds, "serverIds");
        long updatedAtMillis = now();
        for (String rawServerId : serverIds) {
            String serverId = normalize(rawServerId);
            if (serverId.isEmpty()) {
                continue;
            }
            statuses.put(serverId, new CachedServerStatus(new ProxyServerStatusEntry(
                    serverId,
                    ProxyServerStatus.UNKNOWN,
                    0,
                    0,
                    ""
            ), updatedAtMillis));
        }
    }

    public Optional<CachedServerStatus> snapshot(String serverId) {
        return Optional.ofNullable(statuses.get(normalize(serverId)));
    }

    public ProxyServerStatusEntry statusOrUnknown(String serverId, int staleAfterSeconds) {
        String normalized = normalize(serverId);
        CachedServerStatus cached = statuses.get(normalized);
        if (cached == null || cached.stale(staleAfterSeconds, now())) {
            return new ProxyServerStatusEntry(normalized, ProxyServerStatus.UNKNOWN, 0, 0, "");
        }
        return cached.entry();
    }

    public Map<String, CachedServerStatus> snapshots() {
        return Map.copyOf(statuses);
    }

    public void clear() {
        statuses.clear();
    }

    private long now() {
        return Instant.now().toEpochMilli();
    }

    private String normalize(String serverId) {
        return Objects.requireNonNull(serverId, "serverId").trim();
    }

    public record CachedServerStatus(
            ProxyServerStatusEntry entry,
            long updatedAtMillis
    ) {
        public boolean stale(int staleAfterSeconds, long nowMillis) {
            if (staleAfterSeconds <= 0) {
                return false;
            }
            return nowMillis - updatedAtMillis >= staleAfterSeconds * 1000L;
        }
    }
}
