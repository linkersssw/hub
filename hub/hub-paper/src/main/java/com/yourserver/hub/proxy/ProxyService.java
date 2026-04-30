package com.yourserver.hub.proxy;

import org.bukkit.entity.Player;

public interface ProxyService {
    void connect(Player player, String serverId);
}
