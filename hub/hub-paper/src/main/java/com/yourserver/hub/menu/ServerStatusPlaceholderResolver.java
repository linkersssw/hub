package com.yourserver.hub.menu;

import com.yourserver.hub.action.Action;
import com.yourserver.hub.action.type.ProxyConnectAction;
import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.MenuItemDefinition;
import com.yourserver.hub.proxy.ServerStatusCache;
import com.yourserver.hub.proxy.ServerStatusFormatter;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class ServerStatusPlaceholderResolver {
    private final ConfigService configService;
    private final ServerStatusCache serverStatusCache;
    private final ServerStatusFormatter serverStatusFormatter;

    public ServerStatusPlaceholderResolver(ConfigService configService, ServerStatusCache serverStatusCache,
                                           ServerStatusFormatter serverStatusFormatter) {
        this.configService = Objects.requireNonNull(configService, "configService");
        this.serverStatusCache = Objects.requireNonNull(serverStatusCache, "serverStatusCache");
        this.serverStatusFormatter = Objects.requireNonNull(serverStatusFormatter, "serverStatusFormatter");
    }

    public Map<String, String> placeholders(MenuItemDefinition item) {
        Objects.requireNonNull(item, "item");

        if (!configService.current().serverStatus().enabled()
                || !configService.current().serverStatus().showInMenu()) {
            return serverStatusFormatter.disabledPlaceholders();
        }

        return proxyTarget(item)
                .map(serverId -> serverStatusFormatter.placeholders(serverStatusCache.statusOrUnknown(
                        serverId,
                        configService.current().serverStatus().staleAfterSeconds()
                )))
                .orElseGet(Map::of);
    }

    private Optional<String> proxyTarget(MenuItemDefinition item) {
        for (Action action : item.actions()) {
            if (action instanceof ProxyConnectAction proxyConnect) {
                return Optional.of(proxyConnect.serverId());
            }
        }
        return Optional.empty();
    }
}
