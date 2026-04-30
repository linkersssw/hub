package com.yourserver.hub.action;

import org.bukkit.entity.Player;

public interface MenuActionHandler {
    void open(Player player, String menuId);
}
