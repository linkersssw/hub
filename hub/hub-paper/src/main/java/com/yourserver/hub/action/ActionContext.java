package com.yourserver.hub.action;

import com.yourserver.hub.message.MessageService;
import com.yourserver.hub.proxy.ProxyService;
import org.bukkit.entity.Player;

import java.util.Objects;

public record ActionContext(
        Player player,
        MessageService messageService,
        ProxyService proxyService,
        MenuActionHandler menuActionHandler,
        ConsoleCommandHandler consoleCommandHandler
) {
    public ActionContext {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(messageService, "messageService");
        Objects.requireNonNull(proxyService, "proxyService");
        Objects.requireNonNull(menuActionHandler, "menuActionHandler");
        Objects.requireNonNull(consoleCommandHandler, "consoleCommandHandler");
    }
}
