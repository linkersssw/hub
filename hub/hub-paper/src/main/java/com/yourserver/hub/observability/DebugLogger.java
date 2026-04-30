package com.yourserver.hub.observability;

import com.yourserver.hub.config.ConfigService;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;
import java.util.function.Supplier;

public final class DebugLogger {
    private static final String DEBUG_PREFIX = "[hub-debug] ";

    private final JavaPlugin plugin;
    private final ConfigService configService;

    public DebugLogger(JavaPlugin plugin, ConfigService configService) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.configService = Objects.requireNonNull(configService, "configService");
    }

    public void log(String message) {
        if (!enabled()) {
            return;
        }
        plugin.getLogger().info(DEBUG_PREFIX + message);
    }

    public void log(Supplier<String> messageSupplier) {
        Objects.requireNonNull(messageSupplier, "messageSupplier");
        if (!enabled()) {
            return;
        }
        plugin.getLogger().info(DEBUG_PREFIX + messageSupplier.get());
    }

    public boolean enabled() {
        return configService.currentOptional()
                .map(runtimeConfig -> runtimeConfig.debug().enabled())
                .orElse(false);
    }
}
