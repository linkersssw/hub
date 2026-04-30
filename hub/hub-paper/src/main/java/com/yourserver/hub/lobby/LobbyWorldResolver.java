package com.yourserver.hub.lobby;

import org.bukkit.World;

interface LobbyWorldResolver {
    World world(String name);

    boolean worldFolderExists(String name);

    World loadWorld(String name);

    int playerCount(World world);
}
