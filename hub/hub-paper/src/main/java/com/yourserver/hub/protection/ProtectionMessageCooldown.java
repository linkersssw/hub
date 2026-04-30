package com.yourserver.hub.protection;

import org.bukkit.entity.Player;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class ProtectionMessageCooldown {
    private final Map<UUID, Map<ProtectionRule, Long>> nextAllowedAt = new ConcurrentHashMap<>();

    boolean tryAcquire(Player player, ProtectionRule rule, int cooldownMs) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(rule, "rule");

        if (cooldownMs <= 0) {
            return true;
        }

        long now = System.currentTimeMillis();
        Map<ProtectionRule, Long> perRule = nextAllowedAt.computeIfAbsent(
                player.getUniqueId(),
                unused -> new ConcurrentHashMap<>()
        );
        long nextAllowed = perRule.getOrDefault(rule, 0L);
        if (nextAllowed > now) {
            return false;
        }

        perRule.put(rule, now + cooldownMs);
        return true;
    }

    void clear(Player player) {
        Objects.requireNonNull(player, "player");
        nextAllowedAt.remove(player.getUniqueId());
    }

    void clearAll() {
        nextAllowedAt.clear();
    }
}
