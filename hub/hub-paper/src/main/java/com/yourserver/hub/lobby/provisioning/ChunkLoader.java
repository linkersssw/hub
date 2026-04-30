package com.yourserver.hub.lobby.provisioning;

import org.bukkit.World;

@FunctionalInterface
interface ChunkLoader {
    void load(World world, int chunkX, int chunkZ);
}
