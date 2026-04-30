package com.yourserver.hub.config.model;

public record ProtectionSettings(
        boolean blockBreak,
        boolean blockPlace,
        boolean blockInteract,
        boolean itemDrop,
        boolean itemPickup,
        boolean pvp,
        boolean hunger,
        boolean weather,
        boolean damage,
        boolean mobSpawn,
        boolean deathMessage,
        boolean offhandSwap,
        int messageCooldownMs
) {
}
