package com.yourserver.hub.lobby;

import org.bukkit.Location;
import org.bukkit.World;

interface LobbySpawnResolver {
    Location spawn(World world);
}
