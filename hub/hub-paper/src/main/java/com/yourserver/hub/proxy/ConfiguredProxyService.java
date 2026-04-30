package com.yourserver.hub.proxy;

import com.yourserver.hub.config.ConfigService;
import com.yourserver.hub.config.model.ProxyFallbackSettings;
import com.yourserver.hub.config.model.ProxySettings;
import org.bukkit.entity.Player;

import java.util.Objects;

public final class ConfiguredProxyService implements ProxyService {
    private final ConfigService configService;
    private final VelocityProxyService velocityProxyService;
    private final BungeeCompatProxyService bungeeCompatProxyService;

    public ConfiguredProxyService(ConfigService configService, VelocityProxyService velocityProxyService,
                                  BungeeCompatProxyService bungeeCompatProxyService) {
        this.configService = Objects.requireNonNull(configService, "configService");
        this.velocityProxyService = Objects.requireNonNull(velocityProxyService, "velocityProxyService");
        this.bungeeCompatProxyService = Objects.requireNonNull(bungeeCompatProxyService, "bungeeCompatProxyService");
    }

    @Override
    public void connect(Player player, String serverId) {
        ProxySettings proxySettings = configService.current().proxy();
        if (proxySettings.fallback().enabled()) {
            bungeeCompatProxyService.connect(player, serverId);
            return;
        }
        velocityProxyService.connect(player, serverId);
    }

    public ProxyStatusSnapshot statusSnapshot() {
        ProxySettings proxySettings = configService.current().proxy();
        ProxyFallbackSettings fallbackSettings = proxySettings.fallback();
        boolean fallbackEnabled = fallbackSettings.enabled();

        if (fallbackEnabled) {
            return new ProxyStatusSnapshot(
                    proxySettings.mode().name(),
                    fallbackSettings.mode().name(),
                    fallbackSettings.channel(),
                    fallbackEnabled,
                    ProxyTransportState.STATELESS,
                    0
            );
        }

        return new ProxyStatusSnapshot(
                proxySettings.mode().name(),
                proxySettings.mode().name(),
                proxySettings.channel(),
                fallbackEnabled,
                velocityProxyService.transportState(),
                velocityProxyService.pendingRequestCount()
        );
    }
}
